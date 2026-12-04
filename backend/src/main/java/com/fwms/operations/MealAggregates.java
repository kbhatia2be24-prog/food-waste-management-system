package com.fwms.operations;

import java.math.BigDecimal;

/**
 * Row shapes returned by the aggregate queries. Grouping is always by meal (or by dish or waste
 * type within a set of meals); any finer bucketing, such as by weekday, is done in Java so that no
 * database-specific date function appears in a query and the same JPQL runs on MySQL and on H2.
 */
public final class MealAggregates {

    private MealAggregates() {
    }

    public record PreparedByMeal(Long mealId, BigDecimal preparedKg) {
    }

    public record WasteByMeal(Long mealId, BigDecimal wasteKg) {
    }

    public record WasteByType(WasteType wasteType, BigDecimal wasteKg) {
    }

    public record WasteByDish(Long foodItemId, String dish, BigDecimal wasteKg) {
    }

    public record BookingsByMeal(Long mealId, Long bookings) {
    }

    public record RatingByDish(Long foodItemId, String dish, Double avgRating, Long responses) {
    }
}
