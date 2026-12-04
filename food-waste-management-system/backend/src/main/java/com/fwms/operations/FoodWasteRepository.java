package com.fwms.operations;

import com.fwms.operations.MealAggregates.WasteByDish;
import com.fwms.operations.MealAggregates.WasteByMeal;
import com.fwms.operations.MealAggregates.WasteByType;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FoodWasteRepository extends JpaRepository<FoodWaste, Long> {

    List<FoodWaste> findByMealId(Long mealId);

    List<FoodWaste> findByMealIdIn(Collection<Long> mealIds);

    void deleteByMealId(Long mealId);

    @Query("""
            select new com.fwms.operations.MealAggregates$WasteByMeal(w.meal.id, sum(w.quantityKg))
            from FoodWaste w
            where w.meal.id in :mealIds
            group by w.meal.id
            """)
    List<WasteByMeal> sumByMeals(@Param("mealIds") Collection<Long> mealIds);

    @Query("""
            select new com.fwms.operations.MealAggregates$WasteByType(w.wasteType, sum(w.quantityKg))
            from FoodWaste w
            where w.meal.id in :mealIds
            group by w.wasteType
            """)
    List<WasteByType> sumByType(@Param("mealIds") Collection<Long> mealIds);

    @Query("""
            select new com.fwms.operations.MealAggregates$WasteByDish(
                   w.foodItem.id, w.foodItem.name, sum(w.quantityKg))
            from FoodWaste w
            where w.meal.id in :mealIds and w.foodItem is not null
            group by w.foodItem.id, w.foodItem.name
            order by sum(w.quantityKg) desc
            """)
    List<WasteByDish> sumByDish(@Param("mealIds") Collection<Long> mealIds);
}
