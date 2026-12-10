package com.cafecorder.service;

import com.cafecorder.dto.SavedCafeDtos.SavedCafeResponse;
import com.cafecorder.exception.OwnPostException;
import com.cafecorder.exception.VisitNotFoundException;
import com.cafecorder.model.Cafe;
import com.cafecorder.model.SavedCafe;
import com.cafecorder.repository.CafeRepository;
import com.cafecorder.repository.SavedCafeRepository;
import com.cafecorder.repository.SavedCafeRepository.SaveCount;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

// The "want to go" list
@Service
@Transactional(readOnly = true)
public class SavedCafeService {

    private final SavedCafeRepository saved;
    private final CafeRepository cafes;

    public SavedCafeService(SavedCafeRepository saved, CafeRepository cafes) {
        this.saved = saved;
        this.cafes = cafes;
    }

    public List<SavedCafeResponse> list(Long userId) {
        return saved.findByUserIdOrderBySavedAtDesc(userId).stream().map(SavedCafeResponse::from).toList();
    }

    // Saves the cafe a shared post is about. Already on the list (same name + neighbourhood) = no change.
    @Transactional
    public SavedCafeResponse save(Long userId, Long visitId) {
        Cafe from = cafes.findByIdAndSharedTrue(visitId).orElseThrow(() -> new VisitNotFoundException(visitId));
        if (from.getUser() != null && userId.equals(from.getUser().getId())) {
            throw new OwnPostException("You can't save your own post");
        }
        SavedCafe entry = saved.findByUserIdAndNameIgnoreCaseAndNeighbourhoodIgnoreCase(userId, from.getName(),
                        from.getNeighbourhood())
                .orElseGet(() -> saved.save(new SavedCafe(userId, from)));
        return SavedCafeResponse.from(entry);
    }

    // a cafe is the same cafe whatever the capitals, matching the unique index on saved_cafes
    public static String key(String name, String neighbourhood) {
        return name.toLowerCase(Locale.ROOT) + "|" + neighbourhood.toLowerCase(Locale.ROOT);
    }

    // how many people have each cafe on their list, in one query
    public Map<String, Long> counts(Collection<String> keys) {
        if (keys.isEmpty()) {
            return Map.of();
        }
        return saved.countByCafe(keys).stream().collect(Collectors.toMap(SaveCount::getCafe, SaveCount::getSaves));
    }

    // how many other people have this cafe on their list
    public long fromOthers(String name, String neighbourhood, Long userId) {
        return saved.countByNameIgnoreCaseAndNeighbourhoodIgnoreCaseAndUserIdNot(name, neighbourhood, userId);
    }

    // removing something that isn't on your list does nothing
    @Transactional
    public void remove(Long userId, Long id) {
        saved.deleteByIdAndUserId(id, userId);
    }
}
