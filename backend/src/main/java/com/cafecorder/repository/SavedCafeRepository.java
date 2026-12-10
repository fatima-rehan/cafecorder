package com.cafecorder.repository;

import com.cafecorder.model.SavedCafe;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface SavedCafeRepository extends JpaRepository<SavedCafe, Long> {

    // the source post is joined in for its photo, instead of one query per saved cafe
    @EntityGraph(attributePaths = "source")
    List<SavedCafe> findByUserIdOrderBySavedAtDesc(Long userId);

    Optional<SavedCafe> findByUserIdAndNameIgnoreCaseAndNeighbourhoodIgnoreCase(Long userId, String name,
                                                                               String neighbourhood);

    @Transactional
    void deleteByIdAndUserId(Long id, Long userId);
}
