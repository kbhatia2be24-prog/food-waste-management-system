package com.fwms.operations;

import com.fwms.operations.MealAggregates.PreparedByMeal;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DailyFoodPreparationRepository extends JpaRepository<DailyFoodPreparation, Long> {

    List<DailyFoodPreparation> findByMealId(Long mealId);

    void deleteByMealId(Long mealId);

    @Query("""
            select new com.fwms.operations.MealAggregates$PreparedByMeal(p.meal.id, sum(p.preparedQtyKg))
            from DailyFoodPreparation p
            where p.meal.id in :mealIds
            group by p.meal.id
            """)
    List<PreparedByMeal> sumByMeals(@Param("mealIds") Collection<Long> mealIds);
}
