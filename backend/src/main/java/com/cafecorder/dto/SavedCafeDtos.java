package com.cafecorder.dto;

import com.cafecorder.model.SavedCafe;
import com.cafecorder.service.PhotoStore;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public final class SavedCafeDtos {

    private SavedCafeDtos() {
    }

    // save the cafe from this shared post
    public record SaveRequest(@NotNull Long visitId) {
    }

    // photoUrl is the thumbnail of the post it was saved from, or null
    public record SavedCafeResponse(Long id, String name, String neighbourhood, String city, String address,
                                    Double latitude, Double longitude, String photoUrl, Instant savedAt) {
        public static SavedCafeResponse from(SavedCafe s) {
            String photo = s.getSource() == null ? null : PhotoStore.thumbUrlOf(s.getSource());
            return new SavedCafeResponse(s.getId(), s.getName(), s.getNeighbourhood(), s.getCity(), s.getAddress(),
                    s.getLatitude(), s.getLongitude(), photo, s.getSavedAt());
        }
    }
}
