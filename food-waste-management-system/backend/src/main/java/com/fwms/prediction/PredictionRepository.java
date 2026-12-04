package com.fwms.prediction;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PredictionRepository extends JpaRepository<Prediction, Long> {

    Optional<Prediction> findFirstByMealIdOrderByCreatedAtDescIdDesc(Long mealId);

    /**
     * Every prediction for the given meals, newest first. Callers keep the first row per meal; a
     * meal can hold several as bookings arrive, and only the latest is shown.
     */
    @Query("""
            select p from Prediction p
            where p.meal.id in :mealIds
            order by p.createdAt desc, p.id desc
            """)
    List<Prediction> findForMeals(@Param("mealIds") Collection<Long> mealIds);

    @Query("""
            select p from Prediction p
            join fetch p.meal m
            join fetch m.mess
            where m.mess.id = :messId
            order by p.createdAt desc, p.id desc
            """)
    List<Prediction> findRecentForMess(@Param("messId") Long messId, Pageable pageable);

    @Query("""
            select p from Prediction p
            join fetch p.meal m
            join fetch m.mess
            order by p.createdAt desc, p.id desc
            """)
    List<Prediction> findRecent(Pageable pageable);

    long countBySource(PredictionSource source);

    long countByCreatedAtAfter(LocalDateTime since);
}
