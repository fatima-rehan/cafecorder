package com.cafecorder.repository;

import com.cafecorder.model.SavedCafe;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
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

    long countByNameIgnoreCaseAndNeighbourhoodIgnoreCaseAndUserIdNot(String name, String neighbourhood, Long userId);

    // how many people saved each cafe, keyed like SavedCafeService.key
    @Query(value = """
            select lower(name) || '|' || lower(neighbourhood) as cafe, count(*) as saves
            from saved_cafes
            where lower(name) || '|' || lower(neighbourhood) in (:keys)
            group by 1
            """, nativeQuery = true)
    List<SaveCount> countByCafe(@Param("keys") Collection<String> keys);

    interface SaveCount {
        String getCafe();
        long getSaves();
    }
}
