package com.fwms.analytics;

import com.fwms.prediction.PredictionDtos.PredictionDto;
import java.util.List;

/** The shapes the dashboards read. Field names are the contract the React client depends on. */
public final class AnalyticsDtos {

    private AnalyticsDtos() {
    }

    public record OverviewDto(
            double preparedKg,
            double servedKg,
            double wastedKg,
            double wastePercent,
            double wasteCostInr,
            double wasteReductionPercent,
            double wastePerStudentBeforeKg,
            double wastePerStudentAfterKg) {
    }

    public record TrendPoint(String label, double value) {
    }

    public record MonthlyTrendPoint(String month, double wastedKg, double costInr) {
    }

    public record AttendancePoint(String date, String mealType, int predicted, int actual) {
    }

    public record TopWastedDish(String name, double wasteKg, String trend) {
    }

    /** Sustainability impact measured against the pre-go-live baseline. */
    public record ImpactDto(
            String goLiveDate,
            double wastePerStudentBeforeKg,
            double wastePerStudentAfterKg,
            double wasteReductionPercent,
            double foodSavedKg,
            double co2eAvoidedKg,
            double co2eFactorKgPerKg,
            double mealsDonatedEquivalent,
            double moneySavedInr) {
    }

    public record OverviewComparisonDto(
            OverviewDto current,
            OverviewDto previous,
            List<TrendPoint> wasteSeries,
            ImpactDto impact) {
    }

    public record LeaderboardEntry(
            Long messId,
            String messName,
            int rank,
            double plateWastePerStudentKg,
            double changeVsLastMonthPercent) {
    }

    public record HeatmapCell(String dayOfWeek, String mealType, double avgWastePercent) {
    }

    public record WasteSplitDto(double kitchenLeftoverKg, double plateWasteKg) {
    }

    public record MenuRecommendation(
            String dish,
            String mealType,
            double avgRating,
            double wastePercent,
            String suggestion) {
    }

    public record MessOverviewDto(Long messId, String messName, OverviewDto overview) {
    }

    public record AdminOverviewDto(
            List<MessOverviewDto> messes,
            OverviewDto combined,
            List<PredictionDto> recentPredictions,
            ImpactDto impact,
            List<LeaderboardEntry> leaderboard) {
    }
}
