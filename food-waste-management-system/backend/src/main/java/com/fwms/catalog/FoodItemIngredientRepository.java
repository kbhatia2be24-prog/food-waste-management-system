package com.fwms.catalog;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FoodItemIngredientRepository extends JpaRepository<FoodItemIngredient, Long> {

    @Query("""
            select fii from FoodItemIngredient fii
            join fetch fii.ingredient
            join fetch fii.foodItem
            where fii.foodItem.id in :foodItemIds
            """)
    List<FoodItemIngredient> findForFoodItems(@Param("foodItemIds") Collection<Long> foodItemIds);

    @Query("""
            select fii from FoodItemIngredient fii
            join fetch fii.ingredient
            join fetch fii.foodItem
            where fii.ingredient.id = :ingredientId
            """)
    List<FoodItemIngredient> findForIngredient(@Param("ingredientId") Long ingredientId);
}
