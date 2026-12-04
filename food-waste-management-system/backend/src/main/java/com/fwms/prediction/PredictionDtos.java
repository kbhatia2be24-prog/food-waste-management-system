package com.fwms.prediction;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * The forecast shapes. The Ml* records are the wire format of the FastAPI service and use snake_case
 * to match its Pydantic models; everything else is the camelCase the React client reads.
 */
public final class PredictionDtos {

    private PredictionDtos() {
    }

    public record PredictRequestForm(
            Long mealId,
            String weather,
            String eventType,
            Integer registered,
            Integer bookings,
            Integer previousAttendance,
            Double plannedKg,
            Double menuPopularity) {
    }

    public record FactorDto(String factor, String label, int contributionStudents) {
    }

    public record PredictionDto(
            Long id,
            Long mealId,
            String mealDate,
            String mealType,
            String messName,
            int predictedAttendance,
            double recommendedKg,
            double expectedWasteKg,
            double baselineKg,
            double reductionPercent,
            String risk,
            String source,
            String message,
            String createdAt,
            Integer rangeLow,
            Integer rangeHigh,
            List<FactorDto> factors) {
    }

    public record ForecastCellDto(
            Long mealId,
            Long messId,
            String messName,
            String mealDate,
            String mealType,
            int predictedAttendance,
            double recommendedKg,
            double expectedWasteKg,
            String risk,
            int rangeLow,
            int rangeHigh,
            String message,
            List<FactorDto> factors) {
    }

    // ---- The FastAPI contract ----

    public record MlPredictRequest(
            String date,
            String mess,
            @JsonProperty("meal_type") String mealType,
            String weather,
            @JsonProperty("event_type") String eventType,
            int registered,
            int bookings,
            @JsonProperty("previous_attendance") double previousAttendance,
            @JsonProperty("menu_popularity") double menuPopularity,
            @JsonProperty("baseline_kg") double baselineKg) {
    }

    public record MlFactorDto(
            String factor,
            String label,
            @JsonProperty("contribution_students") int contributionStudents) {
    }

    public record MlPredictResponse(
            @JsonProperty("predicted_attendance") int predictedAttendance,
            @JsonProperty("recommended_kg") double recommendedKg,
            @JsonProperty("expected_waste_kg") double expectedWasteKg,
            @JsonProperty("reduction_percent") double reductionPercent,
            String risk,
            String message,
            @JsonProperty("range_low") int rangeLow,
            @JsonProperty("range_high") int rangeHigh,
            @JsonProperty("model_version") String modelVersion,
            List<MlFactorDto> factors) {
    }

    public record MlBatchPredictRequest(List<MlPredictRequest> items) {
    }

    public record MlBatchPredictResponse(List<MlPredictResponse> items) {
    }

    public record AnomalyDto(
            String date,
            String mess,
            String mealType,
            @JsonProperty("waste_per_student") double wastePerStudent,
            @JsonProperty("waste_percent") double wastePercent,
            @JsonProperty("anomaly_score") double anomalyScore,
            @JsonProperty("is_anomaly") boolean anomaly,
            @JsonProperty("likely_reason") String likelyReason) {
    }
}
