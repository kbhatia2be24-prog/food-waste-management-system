package com.fwms.manager;

import com.fwms.common.BusinessRuleException;
import com.fwms.common.NotFoundException;
import com.fwms.feedback.Feedback;
import com.fwms.feedback.FeedbackRepository;
import com.fwms.feedback.FeedbackStatus;
import com.fwms.manager.ManagerDtos.IssueDto;
import com.fwms.manager.ManagerDtos.MealSummaryDto;
import com.fwms.manager.ManagerDtos.TodayMealDto;
import com.fwms.meal.Meal;
import com.fwms.meal.MealRepository;
import com.fwms.operations.FoodConsumption;
import com.fwms.operations.FoodConsumptionRepository;
import com.fwms.operations.MealAggregates.BookingsByMeal;
import com.fwms.operations.MealAggregates.PreparedByMeal;
import com.fwms.operations.MealAggregates.WasteByMeal;
import com.fwms.operations.DailyFoodPreparationRepository;
import com.fwms.operations.FoodWaste;
import com.fwms.operations.FoodWasteRepository;
import com.fwms.operations.WasteType;
import com.fwms.operations.MealAttendanceRepository;
import com.fwms.prediction.Prediction;
import com.fwms.prediction.PredictionDtos.PredictionDto;
import com.fwms.prediction.PredictionRepository;
import com.fwms.prediction.PredictionService;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The manager's day board and meal history. The board's job is to answer one question without the
 * manager having to open anything: what still needs doing today.
 */
@Service
@Transactional(readOnly = true)
public class ManagerBoardService {

    private final MealRepository meals;
    private final DailyFoodPreparationRepository preparations;
    private final FoodConsumptionRepository consumption;
    private final FoodWasteRepository wastes;
    private final MealAttendanceRepository attendance;
    private final PredictionRepository predictions;
    private final PredictionService predictionService;
    private final FeedbackRepository feedback;

    public ManagerBoardService(MealRepository meals,
                               DailyFoodPreparationRepository preparations,
                               FoodConsumptionRepository consumption,
                               FoodWasteRepository wastes,
                               MealAttendanceRepository attendance,
                               PredictionRepository predictions,
                               PredictionService predictionService,
                               FeedbackRepository feedback) {
        this.meals = meals;
        this.preparations = preparations;
        this.consumption = consumption;
        this.wastes = wastes;
        this.attendance = attendance;
        this.predictions = predictions;
        this.predictionService = predictionService;
        this.feedback = feedback;
    }

    public List<TodayMealDto> board(Long messId, LocalDate date) {
        List<Meal> day = meals.findByMessIdAndMealDateOrderByMealType(messId, date);
        if (day.isEmpty()) {
            return List.of();
        }
        List<Long> ids = day.stream().map(Meal::getId).toList();

        Map<Long, Double> preparedKg = new HashMap<>();
        for (PreparedByMeal row : preparations.sumByMeals(ids)) {
            preparedKg.put(row.mealId(), row.preparedKg().doubleValue());
        }
        Map<Long, Double> wasteKg = new HashMap<>();
        for (WasteByMeal row : wastes.sumByMeals(ids)) {
            wasteKg.put(row.mealId(), row.wasteKg().doubleValue());
        }
        Map<Long, FoodConsumption> served = new HashMap<>();
        for (FoodConsumption row : consumption.findByMealIdIn(ids)) {
            served.put(row.getMeal().getId(), row);
        }
        Map<Long, Double> leftoverKg = new HashMap<>();
        for (FoodWaste row : wastes.findByMealIdIn(ids)) {
            if (row.getWasteType() == WasteType.KITCHEN_LEFTOVER && row.getQuantityKg() != null) {
                leftoverKg.merge(row.getMeal().getId(), row.getQuantityKg().doubleValue(), Double::sum);
            }
        }
        Map<Long, Prediction> latest = latestPerMeal(ids);
        LocalDate today = LocalDate.now();

        return day.stream().map(meal -> {
            boolean hasPrediction = latest.containsKey(meal.getId());
            boolean hasPreparation = preparedKg.getOrDefault(meal.getId(), 0.0) > 0;
            boolean hasService = served.containsKey(meal.getId());
            boolean hasWaste = wasteKg.containsKey(meal.getId());
            PredictionDto prediction = hasPrediction
                    ? predictionService.toDto(latest.get(meal.getId()))
                    : null;
            return new TodayMealDto(
                    meal.getId(),
                    meal.getMealType().name(),
                    meal.getMealDate().toString(),
                    hasPrediction,
                    hasPreparation,
                    hasService,
                    hasWaste,
                    nextAction(hasPrediction, hasPreparation, hasService, hasWaste,
                            leftoverKg.getOrDefault(meal.getId(), 0.0) > 0),
                    // A past meal with nothing recorded is the one the manager needs to chase.
                    meal.getMealDate().isBefore(today) && !(hasPreparation && hasService),
                    prediction);
        }).toList();
    }

    /**
     * The one thing left to do on this meal. These strings are the labels the client puts on its
     * action button, so they are part of the contract rather than free text.
     */
    private static String nextAction(boolean hasPrediction, boolean hasPreparation,
                                     boolean hasService, boolean hasWaste, boolean hasLeftover) {
        if (!hasPrediction) {
            return "Request prediction";
        }
        if (!hasPreparation) {
            return "Log preparation";
        }
        if (!hasService) {
            return "Log service";
        }
        if (!hasWaste) {
            return "Log waste";
        }
        // Only kitchen leftover can be given away; food already on a plate cannot.
        return hasLeftover ? "Report surplus" : "Done";
    }

    public List<MealSummaryDto> mealHistory(Long messId, LocalDate from, LocalDate to) {
        List<Meal> window =
                meals.findByMessIdAndMealDateBetweenOrderByMealDateAscMealTypeAsc(messId, from, to);
        if (window.isEmpty()) {
            return List.of();
        }
        List<Long> ids = window.stream().map(Meal::getId).toList();

        Map<Long, Double> preparedKg = new HashMap<>();
        for (PreparedByMeal row : preparations.sumByMeals(ids)) {
            preparedKg.put(row.mealId(), row.preparedKg().doubleValue());
        }
        Map<Long, Double> wasteKg = new HashMap<>();
        for (WasteByMeal row : wastes.sumByMeals(ids)) {
            wasteKg.put(row.mealId(), row.wasteKg().doubleValue());
        }
        Map<Long, Long> bookings = new HashMap<>();
        for (BookingsByMeal row : attendance.countBookings(ids)) {
            bookings.put(row.mealId(), row.bookings());
        }
        Map<Long, FoodConsumption> served = new HashMap<>();
        for (FoodConsumption row : consumption.findByMealIdIn(ids)) {
            served.put(row.getMeal().getId(), row);
        }

        return window.stream().map(meal -> {
            FoodConsumption service = served.get(meal.getId());
            Long booked = bookings.get(meal.getId());
            return new MealSummaryDto(
                    meal.getId(),
                    meal.getMealDate().toString(),
                    meal.getMealType().name(),
                    meal.getWeather() == null ? null : meal.getWeather().name(),
                    meal.getEventType() == null ? null : meal.getEventType().name(),
                    meal.getRegisteredStudents() == null ? 0 : meal.getRegisteredStudents(),
                    booked == null ? null : booked.intValue(),
                    round(preparedKg.getOrDefault(meal.getId(), 0.0)),
                    service == null || service.getServedQtyKg() == null
                            ? 0 : service.getServedQtyKg().doubleValue(),
                    round(wasteKg.getOrDefault(meal.getId(), 0.0)),
                    service == null ? null : service.getStudentsServed());
        }).toList();
    }

    public List<IssueDto> issues(Long messId) {
        return feedback.findIssuesForMess(messId).stream()
                .map(row -> new IssueDto(
                        row.getId(),
                        row.getMeal().getId(),
                        row.getMeal().getMealDate().toString(),
                        row.getMeal().getMealType().name(),
                        row.getStudent().getUser().getFullName(),
                        row.getComment(),
                        row.getStatus() == FeedbackStatus.RESOLVED,
                        row.getCreatedAt() == null ? null : row.getCreatedAt().toString()))
                .toList();
    }

    @Transactional
    public IssueDto resolveIssue(Long feedbackId, Long messId) {
        Feedback row = feedback.findById(feedbackId)
                .orElseThrow(() -> new NotFoundException("That report does not exist."));
        if (messId != null && !row.getMeal().getMess().getId().equals(messId)) {
            throw new BusinessRuleException("That report was raised in another mess.");
        }
        row.setStatus(FeedbackStatus.RESOLVED);
        feedback.save(row);
        return new IssueDto(
                row.getId(),
                row.getMeal().getId(),
                row.getMeal().getMealDate().toString(),
                row.getMeal().getMealType().name(),
                row.getStudent().getUser().getFullName(),
                row.getComment(),
                true,
                row.getCreatedAt() == null ? null : row.getCreatedAt().toString());
    }

    /** Predictions come back newest first, so the first row seen for a meal is the current one. */
    private Map<Long, Prediction> latestPerMeal(List<Long> mealIds) {
        Map<Long, Prediction> latest = new HashMap<>();
        for (Prediction row : predictions.findForMeals(mealIds)) {
            latest.putIfAbsent(row.getMeal().getId(), row);
        }
        return latest;
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
