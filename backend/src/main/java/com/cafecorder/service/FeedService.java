package com.cafecorder.service;

import com.cafecorder.dto.FeedDtos.FeedItem;
import com.cafecorder.dto.FeedDtos.MapCafe;
import com.cafecorder.dto.FeedDtos.TopCafe;
import com.cafecorder.exception.VisitNotFoundException;
import com.cafecorder.model.Cafe;
import com.cafecorder.model.CafeKind;
import com.cafecorder.repository.CafeRepository;
import com.cafecorder.repository.CafeRepository.TopCafeView;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.springframework.data.domain.Sort.Direction.DESC;

// The public side: everyone's shared visits
@Service
@Transactional(readOnly = true)
public class FeedService {

    public enum FeedSort { RECENT, TOP }

    static final int PAGE_SIZE = 30;
    static final int TOP_CAFES = 12;
    static final int MAP_PINS = 500;
    static final int CAFE_POSTS = 60;

    private final CafeRepository repository;
    private final LikeService likes;
    private final SavedCafeService saves;

    public FeedService(CafeRepository repository, LikeService likes, SavedCafeService saves) {
        this.repository = repository;
        this.likes = likes;
        this.saves = saves;
    }

    // page 0 is the newest (or best) 30; the frontend asks for the next page with "Load more"
    // kind and city are optional on all three: null (or a blank city) means every cafe
    public List<FeedItem> photos(FeedSort sort, CafeKind kind, String city, int page) {
        Sort order = sort == FeedSort.TOP
                ? Sort.by(DESC, "rating").and(Sort.by(DESC, "visitDate")).and(Sort.by(DESC, "id"))
                : Sort.by(DESC, "visitDate").and(Sort.by(DESC, "id"));
        PageRequest request = PageRequest.of(Math.max(page, 0), PAGE_SIZE, order);
        String place = trimToNull(city);
        List<Cafe> visits;
        if (place == null) {
            visits = kind == null
                    ? repository.findBySharedTrue(request)
                    : repository.findBySharedTrueAndKindsContaining(kind, request);
        } else {
            visits = kind == null
                    ? repository.findBySharedTrueAndCityIgnoreCase(place, request)
                    : repository.findBySharedTrueAndCityIgnoreCaseAndKindsContaining(place, kind, request);
        }
        Map<Long, Long> likes = this.likes.counts(visits.stream().map(Cafe::getId).toList());
        return visits.stream().map(c -> FeedItem.from(c, likes.getOrDefault(c.getId(), 0L))).toList();
    }

    // one shared post, for opening a top cafe; private visits look the same as missing ones
    public FeedItem post(Long id) {
        Cafe visit = repository.findByIdAndSharedTrue(id).orElseThrow(() -> new VisitNotFoundException(id));
        return FeedItem.from(visit, likes.counts(List.of(id)).getOrDefault(id, 0L));
    }

    // every post behind a top cafe card, in the order asked (the card lists them best-rated first).
    // Private or missing ones are skipped; at most CAFE_POSTS so a long list can't make a huge query.
    public List<FeedItem> posts(List<Long> ids) {
        List<Long> asked = ids.stream().distinct().limit(CAFE_POSTS).toList();
        if (asked.isEmpty()) {
            return List.of();
        }
        Map<Long, Cafe> found = repository.findByIdInAndSharedTrue(asked).stream()
                .collect(Collectors.toMap(Cafe::getId, c -> c));
        Map<Long, Long> likes = this.likes.counts(found.keySet());
        return asked.stream().filter(found::containsKey)
                .map(id -> FeedItem.from(found.get(id), likes.getOrDefault(id, 0L))).toList();
    }

    // likes are added up in the query; saves come in one more query for the whole list
    public List<TopCafe> topCafes(FeedSort sort, CafeKind kind, String city) {
        List<TopCafeView> top = repository.findTopCafes(nameOf(kind), trimToNull(city), sort.name(), TOP_CAFES);
        Map<String, Long> saveCounts = saves.counts(top.stream().map(FeedService::keyOf).toList());
        return top.stream().map(v -> TopCafe.from(v, saveCounts.getOrDefault(keyOf(v), 0L))).toList();
    }

    private static String keyOf(TopCafeView v) {
        return SavedCafeService.key(v.getName(), v.getNeighbourhood());
    }

    public List<MapCafe> mapCafes(CafeKind kind, String city) {
        return repository.findMapCafes(nameOf(kind), trimToNull(city), MAP_PINS).stream().map(MapCafe::from).toList();
    }

    public List<String> cities() {
        return repository.findSharedCities();
    }

    private static String nameOf(CafeKind kind) {
        return kind == null ? null : kind.name();
    }

    private static String trimToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
