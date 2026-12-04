package com.fwms.analytics;

import com.fwms.meal.MealType;
import java.time.LocalDate;

/**
 * One meal with its measured quantities already joined together. Loading a window of meals into
 * these rows once, then deriving every chart from them in memory, keeps the number of queries
 * constant no matter how many panels a dashboard shows.
 */
record MealMetrics(
        Long mealId,
        Long messId,
        LocalDate mealDate,
        MealType mealType,
        int registeredStudents,
        double preparedKg,
        double servedKg,
        double wasteKg,
        Integer studentsServed,
        Integer bookings) {

    /** Waste as a share of what was cooked. Zero when nothing was cooked, rather than infinity. */
    double wastePercent() {
        return preparedKg <= 0 ? 0 : wasteKg / preparedKg * 100;
    }

    boolean hasService() {
        return studentsServed != null;
    }
}
