package com.cafecorder.service;

import com.cafecorder.dto.SavedCafeDtos.SavedCafeResponse;
import com.cafecorder.exception.VisitNotFoundException;
import com.cafecorder.model.Cafe;
import com.cafecorder.model.SavedCafe;
import com.cafecorder.repository.CafeRepository;
import com.cafecorder.repository.SavedCafeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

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
        SavedCafe entry = saved.findByUserIdAndNameIgnoreCaseAndNeighbourhoodIgnoreCase(userId, from.getName(),
                        from.getNeighbourhood())
                .orElseGet(() -> saved.save(new SavedCafe(userId, from)));
        return SavedCafeResponse.from(entry);
    }

    // removing something that isn't on your list does nothing
    @Transactional
    public void remove(Long userId, Long id) {
        saved.deleteByIdAndUserId(id, userId);
    }
}
