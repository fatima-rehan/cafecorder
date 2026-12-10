package com.cafecorder.dto;

import com.cafecorder.model.Cafe;
import com.cafecorder.model.CafeKind;
import com.cafecorder.model.NoiseLevel;
import com.cafecorder.model.Seating;
import com.cafecorder.model.StudyCafe;
import com.cafecorder.repository.CafeRepository.MapCafeView;
import com.cafecorder.repository.CafeRepository.TopCafeView;
import com.cafecorder.service.PhotoStore;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

// What the public feed shows: the cafe, the drink, the price, the rating and who shared it. Never the email.
public final class FeedDtos {

    private FeedDtos() {
    }

    // author is null when the poster chose to hide their name, notes when they kept them private.
    // The wifi to noise details are only filled in for work sessions.
    public record FeedItem(Long id, String name, String neighbourhood, LocalDate visitDate, String order,
                           BigDecimal price, List<ExtraItem> extras, BigDecimal total,
                           int rating, String photoUrl, boolean studySpot, String author, String address, String city,
                           List<CafeKind> kinds, String thumbUrl, long likes, String notes,
                           Boolean hasWifi, Boolean hasOutlets, Seating seating, String laptopPolicy,
                           NoiseLevel noiseLevel) {
        public static FeedItem from(Cafe c, long likes) {
            String author = !c.isShowName() ? null
                    : c.getUser() != null ? c.getUser().getDisplayName() : "A CafeCorder user";
            StudyCafe s = c instanceof StudyCafe study ? study : null;
            return new FeedItem(c.getId(), c.getName(), c.getNeighbourhood(), c.getVisitDate(), c.getOrder(),
                    c.getPrice(), ExtraItem.from(c.getExtras()), c.getTotal(),
                    c.getRating(), PhotoStore.urlOf(c), c.isStudySpot(), author, c.getAddress(), c.getCity(),
                    VisitResponse.sortedKinds(c), PhotoStore.thumbUrlOf(c), likes,
                    c.isShareNotes() ? c.getNotes() : null,
                    s == null ? null : s.getHasWifi(), s == null ? null : s.getHasOutlets(),
                    s == null ? null : s.getSeating(), s == null ? null : s.getLaptopPolicy(),
                    s == null ? null : s.getNoiseLevel());
        }
    }

    // One pin on the map: every shared visit to the same cafe (name + address) rolled into one.
    // averageRating is null when none of the visits were rated.
    public record MapCafe(String name, String address, String city, double latitude, double longitude, long visits,
                          Double averageRating, String coverPhoto, List<Long> visitIds) {
        public static MapCafe from(MapCafeView v) {
            Double rating = v.getAverageRating() == null ? null
                    : v.getAverageRating().setScale(1, RoundingMode.HALF_UP).doubleValue();
            return new MapCafe(v.getName(), v.getAddress(), v.getCity(), v.getLatitude(), v.getLongitude(), v.getVisits(),
                    rating, v.getCoverPhoto(), ids(v.getVisitIds()));
        }
    }

    // "3,26" -> [3, 26]
    private static List<Long> ids(String commaSeparated) {
        return commaSeparated == null ? List.of()
                : Arrays.stream(commaSeparated.split(",")).map(Long::valueOf).toList();
    }

    // city is null when none of the visits had one; likes add up all its visits, saves count everyone's list.
    // visitId is the best-rated visit (opened and liked from the card), visitIds all of them.
    public record TopCafe(String name, String neighbourhood, String city, double averageRating, long visits,
                          String coverPhoto, Long visitId, long likes, long saves, List<Long> visitIds) {
        public static TopCafe from(TopCafeView v, long saves) {
            return new TopCafe(v.getName(), v.getNeighbourhood(), v.getCity(),
                    v.getAverageRating().setScale(1, RoundingMode.HALF_UP).doubleValue(),
                    v.getVisits(), v.getCoverPhoto(), v.getVisitId(),
                    v.getLikes() == null ? 0 : v.getLikes(), saves, ids(v.getVisitIds()));
        }
    }
}
