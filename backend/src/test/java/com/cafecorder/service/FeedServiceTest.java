package com.cafecorder.service;

import com.cafecorder.dto.FeedDtos.FeedItem;
import com.cafecorder.dto.FeedDtos.TopCafe;
import com.cafecorder.exception.VisitNotFoundException;
import com.cafecorder.model.Cafe;
import com.cafecorder.model.CafeKind;
import com.cafecorder.model.NoiseLevel;
import com.cafecorder.model.Seating;
import com.cafecorder.model.StudyCafe;
import com.cafecorder.repository.CafeRepository;
import com.cafecorder.repository.CafeRepository.TopCafeView;
import com.cafecorder.service.FeedService.FeedSort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FeedServiceTest {

    @Mock
    private CafeRepository repository;

    @Mock
    private LikeService likes;

    @Mock
    private SavedCafeService saves;

    @InjectMocks
    private FeedService feed;

    @Test
    void topSortAsksForBestRatedFirstAndCapsThePage() {
        when(repository.findBySharedTrue(any())).thenReturn(List.of());

        feed.photos(FeedSort.TOP, null, null, 0);

        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findBySharedTrue(page.capture());
        assertThat(page.getValue().getPageSize()).isEqualTo(30);
        assertThat(page.getValue().getSort().getOrderFor("rating").getDirection()).isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void laterPagesReachOlderPostsAndANegativePageMeansTheFirst() {
        when(repository.findBySharedTrue(any())).thenReturn(List.of());

        feed.photos(FeedSort.RECENT, null, null, 2);
        feed.photos(FeedSort.RECENT, null, null, -5);

        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(repository, times(2)).findBySharedTrue(page.capture());
        assertThat(page.getAllValues()).extracting(Pageable::getOffset).containsExactly(60L, 0L);
    }

    @Test
    void aKindNarrowsEveryTabAndNoKindMeansEverything() {
        when(repository.findBySharedTrueAndKindsContaining(eq(CafeKind.MATCHA), any())).thenReturn(List.of());

        feed.photos(FeedSort.RECENT, CafeKind.MATCHA, null, 0);
        feed.topCafes(FeedSort.TOP, CafeKind.MATCHA, null);
        feed.mapCafes(CafeKind.MATCHA, null);
        feed.topCafes(FeedSort.RECENT, null, null);

        verify(repository).findBySharedTrueAndKindsContaining(eq(CafeKind.MATCHA), any());
        verify(repository, never()).findBySharedTrue(any());
        verify(repository).findTopCafes("MATCHA", null, "TOP", 12);
        verify(repository).findMapCafes("MATCHA", null, 500);
        verify(repository).findTopCafes(null, null, "RECENT", 12);
    }

    @Test
    void aCityNarrowsEveryTabAndCombinesWithKindAndABlankCityMeansAll() {
        when(repository.findBySharedTrueAndCityIgnoreCase(eq("Dubai"), any())).thenReturn(List.of());
        when(repository.findBySharedTrueAndCityIgnoreCaseAndKindsContaining(eq("Dubai"), eq(CafeKind.YEMENI), any()))
                .thenReturn(List.of());
        when(repository.findBySharedTrue(any())).thenReturn(List.of());

        feed.photos(FeedSort.RECENT, null, " Dubai ", 0);
        feed.photos(FeedSort.RECENT, CafeKind.YEMENI, "Dubai", 0);
        feed.photos(FeedSort.RECENT, null, "  ", 0);
        feed.topCafes(FeedSort.TOP, CafeKind.YEMENI, "Dubai");
        feed.mapCafes(null, " Dubai");

        verify(repository).findBySharedTrueAndCityIgnoreCase(eq("Dubai"), any());
        verify(repository).findBySharedTrueAndCityIgnoreCaseAndKindsContaining(eq("Dubai"), eq(CafeKind.YEMENI), any());
        verify(repository).findBySharedTrue(any());
        verify(repository).findTopCafes("YEMENI", "Dubai", "TOP", 12);
        verify(repository).findMapCafes(null, "Dubai", 500);
    }

    @Test
    void visitsFromBeforeAccountsShowAGenericAuthor() {
        Cafe orphan = new Cafe("Sam James", "Harbord", LocalDate.of(2026, 9, 1), "Cortado", BigDecimal.TEN, 4);
        when(repository.findBySharedTrue(any())).thenReturn(List.of(orphan));

        List<FeedItem> items = feed.photos(FeedSort.RECENT, null, null, 0);

        assertThat(items).singleElement().extracting(FeedItem::author).isEqualTo("A CafeCorder user");
    }

    @Test
    void eachPostCarriesItsLikeCountFetchedInOneGo() {
        Cafe liked = new Cafe("Sam James", "Harbord", LocalDate.of(2026, 9, 1), "Cortado", BigDecimal.TEN, 4);
        Cafe notLiked = new Cafe("Pilot", "Leslieville", LocalDate.of(2026, 9, 2), "Latte", BigDecimal.TEN, 3);
        ReflectionTestUtils.setField(liked, "id", 5L);
        ReflectionTestUtils.setField(notLiked, "id", 6L);
        when(repository.findBySharedTrue(any())).thenReturn(List.of(liked, notLiked));
        when(likes.counts(List.of(5L, 6L))).thenReturn(Map.of(5L, 3L));

        List<FeedItem> items = feed.photos(FeedSort.RECENT, null, null, 0);

        assertThat(items).extracting(FeedItem::likes).containsExactly(3L, 0L);
        verify(likes, times(1)).counts(any());
    }

    @Test
    void aTopCafeOpensAllItsPostsInTheCardsOrderSkippingPrivateOnes() {
        Cafe best = new Cafe("18 Feet", "TMU", LocalDate.of(2026, 8, 3), "Matcha", BigDecimal.TEN, 5);
        Cafe other = new Cafe("18 Feet", "TMU", LocalDate.of(2026, 9, 1), "Latte", BigDecimal.TEN, 4);
        ReflectionTestUtils.setField(best, "id", 3L);
        ReflectionTestUtils.setField(other, "id", 26L);
        when(repository.findByIdInAndSharedTrue(List.of(3L, 26L, 40L))).thenReturn(List.of(other, best));
        when(likes.counts(any())).thenReturn(Map.of(26L, 2L));

        List<FeedItem> posts = feed.posts(List.of(3L, 26L, 40L, 3L));

        assertThat(posts).extracting(FeedItem::id).containsExactly(3L, 26L);
        assertThat(posts).extracting(FeedItem::likes).containsExactly(0L, 2L);
        assertThat(feed.posts(List.of())).isEmpty();
    }

    @Test
    void openingOnePostBringsItsLikeCountAndAPrivateOneIsNotFound() {
        Cafe shared = new Cafe("Sam James", "Harbord", LocalDate.of(2026, 9, 1), "Cortado", BigDecimal.TEN, 4);
        ReflectionTestUtils.setField(shared, "id", 5L);
        when(repository.findByIdAndSharedTrue(5L)).thenReturn(Optional.of(shared));
        when(repository.findByIdAndSharedTrue(6L)).thenReturn(Optional.empty());
        when(likes.counts(List.of(5L))).thenReturn(Map.of(5L, 2L));

        assertThat(feed.post(5L).likes()).isEqualTo(2L);
        assertThatThrownBy(() -> feed.post(6L)).isInstanceOf(VisitNotFoundException.class);
    }

    @Test
    void aPostWithTheNameHiddenHasNoAuthor() {
        Cafe hidden = new Cafe("Sam James", "Harbord", LocalDate.of(2026, 9, 1), "Cortado", BigDecimal.TEN, 4);
        hidden.setShowName(false);
        when(repository.findBySharedTrue(any())).thenReturn(List.of(hidden));

        List<FeedItem> items = feed.photos(FeedSort.RECENT, null, null, 0);

        assertThat(items).singleElement().extracting(FeedItem::author).isNull();
    }

    @Test
    void notesOnlyShowOnTheFeedWhenShared() {
        Cafe shared = new Cafe("Sam James", "Harbord", LocalDate.of(2026, 9, 1), "Cortado", BigDecimal.TEN, 4);
        shared.setNotes("yumm!", true);
        Cafe kept = new Cafe("Pilot", "Leslieville", LocalDate.of(2026, 9, 2), "Latte", null, 3);
        kept.setNotes("my secret order", false);
        when(repository.findBySharedTrue(any())).thenReturn(List.of(shared, kept));

        List<FeedItem> items = feed.photos(FeedSort.RECENT, null, null, 0);

        assertThat(items).extracting(FeedItem::notes).containsExactly("yumm!", null);
        assertThat(items.get(1).price()).as("price is optional").isNull();
    }

    @Test
    void workSessionDetailsAreSharedButNotForRegularVisits() {
        Cafe work = new StudyCafe("Sam James", "Harbord", LocalDate.of(2026, 9, 1), "Cortado", BigDecimal.TEN, 4,
                true, false, Seating.LIMITED, "No laptops after 5pm", NoiseLevel.QUIET);
        Cafe regular = new Cafe("Pilot", "Leslieville", LocalDate.of(2026, 9, 2), "Latte", BigDecimal.TEN, 3);
        when(repository.findBySharedTrue(any())).thenReturn(List.of(work, regular));

        List<FeedItem> items = feed.photos(FeedSort.RECENT, null, null, 0);

        assertThat(items.get(0).hasWifi()).isTrue();
        assertThat(items.get(0).seating()).isEqualTo(Seating.LIMITED);
        assertThat(items.get(0).laptopPolicy()).isEqualTo("No laptops after 5pm");
        assertThat(items.get(1).seating()).isNull();
    }

    @Test
    void topCafesCarryTheLikesOfAllTheirVisitsAndHowManySavedThem() {
        TopCafeView view = mock(TopCafeView.class);
        when(view.getName()).thenReturn("18 Feet");
        when(view.getNeighbourhood()).thenReturn("TMU");
        when(view.getAverageRating()).thenReturn(new BigDecimal("5"));
        when(view.getLikes()).thenReturn(4L);
        when(view.getVisitIds()).thenReturn("3,26");
        when(repository.findTopCafes(null, null, "TOP", 12)).thenReturn(List.of(view));
        when(saves.counts(List.of("18 feet|tmu"))).thenReturn(Map.of("18 feet|tmu", 2L));

        TopCafe top = feed.topCafes(FeedSort.TOP, null, null).getFirst();

        assertThat(top.likes()).isEqualTo(4L);
        assertThat(top.visitIds()).containsExactly(3L, 26L);
        assertThat(top.saves()).isEqualTo(2L);
    }

    @Test
    void topCafesRoundsTheAverageToOneDecimal() {
        TopCafeView view = mock(TopCafeView.class);
        when(view.getName()).thenReturn("18Feet");
        when(view.getNeighbourhood()).thenReturn("Queen West");
        when(view.getAverageRating()).thenReturn(new BigDecimal("4.66666"));
        when(view.getVisits()).thenReturn(3L);
        when(repository.findTopCafes(null, null, "TOP", 12)).thenReturn(List.of(view));

        List<TopCafe> top = feed.topCafes(FeedSort.TOP, null, null);

        assertThat(top).singleElement().satisfies(c -> {
            assertThat(c.averageRating()).isEqualTo(4.7);
            assertThat(c.visits()).isEqualTo(3);
        });
    }
}
