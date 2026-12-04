package com.fwms.analytics;

import com.fwms.meal.Meal;
import com.fwms.mess.Mess;
import com.fwms.mess.MessRepository;
import com.fwms.prediction.PredictionDtos.AnomalyDto;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Finds the meals that wasted far more than that mess and meal slot usually does.
 *
 * <p>The comparison is made within each mess and meal type rather than across all of them, because
 * a dinner for 800 and a breakfast for 300 are not comparable, and a score is only reported once a
 * group has enough meals for a spread to mean anything. This runs in Java rather than in the model
 * service: it needs no training, so it works on the first day the system is used.
 */
@Service
@Transactional(readOnly = true)
public class AnomalyService {

    /** Below this many meals in a group, a standard deviation is not worth quoting. */
    private static final int MIN_GROUP = 5;

    /** How far from the group's norm counts as an anomaly, in standard deviations. */
    private static final double THRESHOLD = 2.0;

    private final AnalyticsService analytics;
    private final MessRepository messes;

    public AnomalyService(AnalyticsService analytics, MessRepository messes) {
        this.analytics = analytics;
        this.messes = messes;
    }

    public List<AnomalyDto> detect(Collection<Long> messIds, LocalDate from, LocalDate to) {
        List<Meal> window = analytics.mealsIn(messIds, from, to);
        List<MealMetrics> rows = analytics.metricsFor(window).stream()
                .filter(MealMetrics::hasService)
                .filter(row -> row.studentsServed() > 0 && row.preparedKg() > 0)
                .toList();
        if (rows.isEmpty()) {
            return List.of();
        }

        Map<Long, String> messNames = new HashMap<>();
        for (Mess mess : messes.findAll()) {
            messNames.put(mess.getId(), mess.getName());
        }

        // Group by mess and meal slot, so each meal is judged against its own kind.
        Map<String, List<MealMetrics>> groups = new HashMap<>();
        for (MealMetrics row : rows) {
            groups.computeIfAbsent(row.messId() + "|" + row.mealType().name(), key -> new ArrayList<>())
                    .add(row);
        }

        List<AnomalyDto> found = new ArrayList<>();
        for (List<MealMetrics> group : groups.values()) {
            double[] perStudent = group.stream()
                    .mapToDouble(AnomalyService::wastePerStudent)
                    .toArray();
            double mean = mean(perStudent);
            double deviation = standardDeviation(perStudent, mean);
            for (MealMetrics row : group) {
                double value = wastePerStudent(row);
                // With too few meals, or none varying, report the figures without a verdict.
                boolean comparable = group.size() >= MIN_GROUP && deviation > 0;
                double score = comparable ? (value - mean) / deviation : 0;
                boolean anomaly = comparable && score >= THRESHOLD;
                found.add(new AnomalyDto(
                        row.mealDate().toString(),
                        messNames.getOrDefault(row.messId(), "Mess " + row.messId()),
                        row.mealType().name(),
                        round(value),
                        round(row.wastePercent()),
                        round(score),
                        anomaly,
                        anomaly ? reason(row, mean, value) : null));
            }
        }
        found.sort(Comparator.comparingDouble(AnomalyDto::anomalyScore).reversed());
        return found;
    }

    /**
     * What the numbers themselves suggest. This is a reading of the recorded figures, not a
     * diagnosis: the manager knows what happened that day and the wording says so.
     */
    private static String reason(MealMetrics row, double groupMean, double value) {
        double overshoot = groupMean <= 0 ? 0 : (value / groupMean - 1) * 100;
        if (row.studentsServed() != null && row.bookings() != null
                && row.bookings() > 0 && row.studentsServed() < row.bookings() * 0.8) {
            return "Far fewer students turned up than had booked, so the food cooked for them was left over.";
        }
        if (row.preparedKg() > 0 && row.servedKg() / row.preparedKg() < 0.7) {
            return "Less than seventy percent of what was cooked was served, which points to over-preparation.";
        }
        return String.format(
                "Waste per student was about %.0f%% above the usual figure for this meal in this mess.",
                overshoot);
    }

    private static double wastePerStudent(MealMetrics row) {
        return row.studentsServed() == null || row.studentsServed() == 0
                ? 0 : row.wasteKg() / row.studentsServed();
    }

    private static double mean(double[] values) {
        double total = 0;
        for (double value : values) {
            total += value;
        }
        return values.length == 0 ? 0 : total / values.length;
    }

    private static double standardDeviation(double[] values, double mean) {
        if (values.length < 2) {
            return 0;
        }
        double sumOfSquares = 0;
        for (double value : values) {
            double difference = value - mean;
            sumOfSquares += difference * difference;
        }
        return Math.sqrt(sumOfSquares / (values.length - 1));
    }

    private static double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }
}
