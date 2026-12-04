package com.fwms.manager;

import com.fwms.prediction.PredictionDtos.PredictionDto;
import java.util.List;

/** The manager's operational screens: the day's board, the daily entry form and the menu editor. */
public final class ManagerDtos {

    private ManagerDtos() {
    }

    public record DailyEntryRequest(
            Long mealId,
            double preparedKg,
            int studentsServed,
            double servedKg,
            double leftoverKg,
            double plateWasteKg) {
    }

    public record DailyEntryResult(
            Long mealId,
            String mealDate,
            String mealType,
            double preparedKg,
            double servedKg,
            double wasteKg,
            int actualAttendance,
            Integer predictedAttendance,
            String risk) {
    }

    public record MenuUpdateRequest(List<Long> foodItemIds) {
    }

    public record MenuImpactRequest(List<Long> newFoodItemIds) {
    }

    public record MenuImpactResponse(PredictionDto current, PredictionDto proposed) {
    }

    /** popularity is the dish's mean rating on a 0-1 scale; the simulator averages it. */
    public record FoodItemOption(Long id, String name, String category, double popularity) {
    }

    public record MenuDto(Long mealId, String mealDate, String mealType, String notes,
                          List<FoodItemOption> items) {
    }

    /** One meal on the day board, with what still needs doing on it. */
    public record TodayMealDto(
            Long mealId,
            String mealType,
            String mealDate,
            boolean hasPrediction,
            boolean hasPreparation,
            boolean hasService,
            boolean hasWaste,
            String nextAction,
            boolean overdue,
            PredictionDto latestPrediction) {
    }

    public record MealSummaryDto(
            Long mealId,
            String mealDate,
            String mealType,
            String weather,
            String eventType,
            int registeredStudents,
            Integer bookings,
            double preparedKg,
            double servedKg,
            double wasteKg,
            Integer studentsServed) {
    }

    public record IssueDto(
            Long id,
            Long mealId,
            String mealDate,
            String mealType,
            String studentName,
            String comment,
            boolean resolved,
            String createdAt) {
    }
}
