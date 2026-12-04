package com.fwms.meal;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MealRepository extends JpaRepository<Meal, Long> {

    Optional<Meal> findByMessIdAndMealDateAndMealType(Long messId, LocalDate mealDate, MealType mealType);

    List<Meal> findByMessIdAndMealDateOrderByMealType(Long messId, LocalDate mealDate);

    List<Meal> findByMessIdAndMealDateBetweenOrderByMealDateAscMealTypeAsc(Long messId, LocalDate from, LocalDate to);

    List<Meal> findByMealDateBetweenOrderByMealDateAscMealTypeAsc(LocalDate from, LocalDate to);

    List<Meal> findByMealDateOrderByMessIdAscMealTypeAsc(LocalDate mealDate);

    /**
     * The meal with its mess already loaded. Anything that forecasts a meal needs the mess name,
     * and by then the request has usually left the transaction the meal was read in, so the lazy
     * proxy would no longer resolve.
     */
    @Query("""
            select m from Meal m
            join fetch m.mess
            where m.id = :mealId
            """)
    Optional<Meal> findWithMess(@Param("mealId") Long mealId);

    /** The same, for a window of meals: the forecast grid labels every cell with its mess. */
    @Query("""
            select m from Meal m
            join fetch m.mess
            where m.mess.id = :messId and m.mealDate between :from and :to
            order by m.mealDate asc, m.mealType asc
            """)
    List<Meal> findWindowWithMess(@Param("messId") Long messId,
                                  @Param("from") LocalDate from,
                                  @Param("to") LocalDate to);

    /** The meal immediately before the given one in the same mess and slot, for the "previous attendance" feature. */
    @Query("""
            select m from Meal m
            where m.mess.id = :messId and m.mealType = :mealType and m.mealDate < :mealDate
            order by m.mealDate desc
            """)
    List<Meal> findPrevious(@Param("messId") Long messId,
                            @Param("mealType") MealType mealType,
                            @Param("mealDate") LocalDate mealDate);
}
