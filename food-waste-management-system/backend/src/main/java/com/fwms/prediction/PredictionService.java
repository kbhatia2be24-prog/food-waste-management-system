package com.fwms.prediction;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fwms.feedback.FeedbackRepository;
import com.fwms.meal.EventType;
import com.fwms.meal.Meal;
import com.fwms.meal.MealRepository;
import com.fwms.meal.Weather;
import com.fwms.menu.Menu;
import com.fwms.menu.MenuItem;
import com.fwms.menu.MenuItemRepository;
import com.fwms.menu.MenuRepository;
import com.fwms.operations.FoodConsumption;
import com.fwms.operations.FoodConsumptionRepository;
import com.fwms.operations.MealAttendanceRepository;
import com.fwms.prediction.PredictionDtos.FactorDto;
import com.fwms.prediction.PredictionDtos.ForecastCellDto;
import com.fwms.prediction.PredictionDtos.MlPredictRequest;
import com.fwms.prediction.PredictionDtos.MlPredictResponse;
import com.fwms.prediction.PredictionDtos.PredictRequestForm;
import com.fwms.prediction.PredictionDtos.PredictionDto;
import com.fwms.user.User;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Produces the forecast for a meal. The model is asked first; when it is unavailable, or has not
 * been trained yet, a rule-based estimate stands in so that the kitchen always has a number and the
 * page always renders. Which of the two answered is recorded on the row as the source, so the
 * admin can see how often the fallback is carrying the system.
 */
@Service
public class PredictionService {

    private static final Logger LOG = LoggerFactory.getLogger(PredictionService.class);

    /** Cook this much over the predicted head count, so a small under-estimate is not a shortage. */
    private static final double SAFETY_BUFFER = 1.05;

    /** Share of what is cooked that historically ends up as waste even when the forecast is good. */
    private static final double RESIDUAL_WASTE_RATE = 0.04;

    private final MealRepository meals;
    private final MenuRepository menus;
    private final MenuItemRepository menuItems;
    private final MealAttendanceRepository attendance;
    private final FoodConsumptionRepository consumption;
    private final FeedbackRepository feedback;
    private final PredictionRepository predictions;
    private final MlClient mlClient;
    private final ObjectMapper objectMapper;
    private final double kgPerStudent;

    public PredictionService(MealRepository meals,
                             MenuRepository menus,
                             MenuItemRepository menuItems,
                             MealAttendanceRepository attendance,
                             FoodConsumptionRepository consumption,
                             FeedbackRepository feedback,
                             PredictionRepository predictions,
                             MlClient mlClient,
                             ObjectMapper objectMapper,
                             @Value("${fwms.impact.kg-per-meal:0.4}") double kgPerStudent) {
        this.meals = meals;
        this.menus = menus;
        this.menuItems = menuItems;
        this.attendance = attendance;
        this.consumption = consumption;
        this.feedback = feedback;
        this.predictions = predictions;
        this.mlClient = mlClient;
        this.objectMapper = objectMapper;
        this.kgPerStudent = kgPerStudent;
    }

    /** Forecasts a meal and keeps the answer, so predicted-versus-actual has history. */
    @Transactional
    public PredictionDto predictAndStore(Meal meal, User requestedBy) {
        return predictAndStore(meal, requestedBy, null);
    }

    /**
     * Stores a forecast for the meal. The overrides are what the manager typed into the request
     * form; passing null forecasts from the meal's own recorded conditions.
     */
    public PredictionDto predictAndStore(Meal meal, User requestedBy, PredictRequestForm overrides) {
        Estimate estimate = estimate(meal, overrides, null);
        Prediction row = new Prediction();
        row.setMeal(meal);
        row.setPredictedAttendance(estimate.attendance());
        row.setRecommendedQtyKg(scale(estimate.recommendedKg()));
        row.setExpectedWasteKg(scale(estimate.expectedWasteKg()));
        row.setBaselineQtyKg(scale(estimate.baselineKg()));
        row.setReductionPercent(scale(estimate.reductionPercent()));
        row.setWasteRisk(estimate.risk());
        row.setSource(estimate.source());
        row.setModelVersion(mlClient.modelVersion().orElse(null));
        row.setInputPayload(toJson(estimate.request()));
        row.setTopFactors(toJson(estimate.factors()));
        row.setMessage(estimate.message());
        row.setRangeLow(estimate.rangeLow());
        row.setRangeHigh(estimate.rangeHigh());
        row.setRequestedBy(requestedBy);
        return toDto(predictions.save(row), estimate.factors());
    }

    /** Forecasts without saving, for the what-if simulator and the menu impact preview. */
    @Transactional(readOnly = true)
    public PredictionDto simulate(Meal meal, PredictRequestForm overrides, List<Long> menuOverride) {
        Estimate estimate = estimate(meal, overrides, menuOverride);
        return new PredictionDto(
                null,
                meal.getId(),
                meal.getMealDate().toString(),
                meal.getMealType().name(),
                meal.getMess().getName(),
                estimate.attendance(),
                round(estimate.recommendedKg()),
                round(estimate.expectedWasteKg()),
                round(estimate.baselineKg()),
                round(estimate.reductionPercent()),
                estimate.risk().name(),
                estimate.source().name(),
                estimate.message(),
                null,
                estimate.rangeLow(),
                estimate.rangeHigh(),
                estimate.factors());
    }

    /**
     * The forecast grid. A meal with a stored prediction shows that one; a meal without gets an
     * estimate computed on the spot and not saved, so the week ahead is never blank.
     */
    @Transactional(readOnly = true)
    public List<ForecastCellDto> forecast(List<Meal> window) {
        if (window.isEmpty()) {
            return List.of();
        }
        Map<Long, Prediction> stored = new HashMap<>();
        for (Prediction row : predictions.findForMeals(window.stream().map(Meal::getId).toList())) {
            stored.putIfAbsent(row.getMeal().getId(), row);
        }
        List<ForecastCellDto> cells = new ArrayList<>(window.size());
        for (Meal meal : window) {
            Prediction row = stored.get(meal.getId());
            PredictionDto dto = row == null ? simulate(meal, null, null) : toDto(row);
            cells.add(new ForecastCellDto(
                    meal.getId(),
                    meal.getMess().getId(),
                    meal.getMess().getName(),
                    dto.mealDate(),
                    dto.mealType(),
                    dto.predictedAttendance(),
                    dto.recommendedKg(),
                    dto.expectedWasteKg(),
                    dto.risk(),
                    dto.rangeLow() == null ? dto.predictedAttendance() : dto.rangeLow(),
                    dto.rangeHigh() == null ? dto.predictedAttendance() : dto.rangeHigh(),
                    dto.message(),
                    dto.factors()));
        }
        return cells;
    }

    @Transactional(readOnly = true)
    public Optional<PredictionDto> latestFor(Long mealId) {
        return predictions.findFirstByMealIdOrderByCreatedAtDescIdDesc(mealId).map(this::toDto);
    }

    public PredictionDto toDto(Prediction row) {
        return toDto(row, readFactors(row.getTopFactors()));
    }

    private PredictionDto toDto(Prediction row, List<FactorDto> factors) {
        return new PredictionDto(
                row.getId(),
                row.getMeal().getId(),
                row.getMeal().getMealDate().toString(),
                row.getMeal().getMealType().name(),
                row.getMeal().getMess().getName(),
                row.getPredictedAttendance(),
                round(row.getRecommendedQtyKg()),
                round(row.getExpectedWasteKg()),
                round(row.getBaselineQtyKg()),
                round(row.getReductionPercent()),
                row.getWasteRisk().name(),
                row.getSource().name(),
                row.getMessage(),
                row.getCreatedAt() == null ? null
                        : row.getCreatedAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                row.getRangeLow(),
                row.getRangeHigh(),
                factors);
    }

    // ---- The estimate itself ----

    private record Estimate(int attendance,
                            double recommendedKg,
                            double expectedWasteKg,
                            double baselineKg,
                            double reductionPercent,
                            Risk risk,
                            PredictionSource source,
                            String message,
                            Integer rangeLow,
                            Integer rangeHigh,
                            MlPredictRequest request,
                            List<FactorDto> factors) {
    }

    private Estimate estimate(Meal meal, PredictRequestForm overrides, List<Long> menuOverride) {
        int registered = meal.getRegisteredStudents() == null ? 0 : meal.getRegisteredStudents();
        if (overrides != null && overrides.registered() != null) {
            registered = overrides.registered();
        }
        int bookings = overrides != null && overrides.bookings() != null
                ? overrides.bookings()
                : (int) attendance.countByMealIdAndWillAttendTrue(meal.getId());
        int previousAttendance = overrides != null && overrides.previousAttendance() != null
                ? overrides.previousAttendance()
                : previousAttendanceFor(meal);
        double menuPopularity = overrides != null && overrides.menuPopularity() != null
                ? overrides.menuPopularity()
                : menuPopularityFor(meal, menuOverride);
        Weather weather = overrides != null && overrides.weather() != null
                ? Weather.valueOf(overrides.weather())
                : meal.getWeather();
        EventType eventType = overrides != null && overrides.eventType() != null
                ? EventType.valueOf(overrides.eventType())
                : meal.getEventType();

        double baselineKg = registered * kgPerStudent;

        MlPredictRequest request = new MlPredictRequest(
                meal.getMealDate().toString(),
                meal.getMess().getName(),
                meal.getMealType().name(),
                weather == null ? null : weather.name(),
                eventType == null ? EventType.NONE.name() : eventType.name(),
                registered,
                bookings,
                previousAttendance,
                menuPopularity,
                baselineKg);

        Optional<MlPredictResponse> modelAnswer = mlClient.predict(request);
        if (modelAnswer.isPresent()) {
            MlPredictResponse answer = modelAnswer.get();
            List<FactorDto> factors = answer.factors() == null ? List.of()
                    : answer.factors().stream()
                            .map(f -> new FactorDto(f.factor(), f.label(), f.contributionStudents()))
                            .toList();
            return new Estimate(answer.predictedAttendance(), answer.recommendedKg(),
                    answer.expectedWasteKg(), baselineKg, answer.reductionPercent(),
                    parseRisk(answer.risk()), PredictionSource.MODEL, answer.message(),
                    answer.rangeLow(), answer.rangeHigh(), request, factors);
        }
        return fallback(registered, bookings, previousAttendance, weather, eventType, baselineKg, request);
    }

    /**
     * The rule-based estimate. Bookings are the strongest signal when they exist; otherwise the same
     * meal's recent attendance is the anchor, adjusted for the event and the weather.
     */
    private Estimate fallback(int registered,
                              int bookings,
                              int previousAttendance,
                              Weather weather,
                              EventType eventType,
                              double baselineKg,
                              MlPredictRequest request) {
        List<FactorDto> factors = new ArrayList<>();
        double estimate;
        if (bookings > 0) {
            // Some students eat without booking, so bookings are a floor rather than the answer.
            estimate = bookings * 1.1;
            factors.add(new FactorDto("bookings", bookings + " students booked", bookings));
        } else if (previousAttendance > 0) {
            estimate = previousAttendance;
            factors.add(new FactorDto("history", "Recent attendance for this meal", previousAttendance));
        } else {
            estimate = registered * 0.75;
            factors.add(new FactorDto("registered", "No bookings yet; assuming three in four attend",
                    (int) Math.round(estimate)));
        }

        double beforeEvent = estimate;
        estimate *= eventMultiplier(eventType);
        if (estimate != beforeEvent) {
            factors.add(new FactorDto("event", "Event: " + eventType.name(),
                    (int) Math.round(estimate - beforeEvent)));
        }

        double beforeWeather = estimate;
        estimate *= weatherMultiplier(weather);
        if (estimate != beforeWeather) {
            factors.add(new FactorDto("weather", "Weather: " + (weather == null ? "unknown" : weather.name()),
                    (int) Math.round(estimate - beforeWeather)));
        }

        int attendanceEstimate = (int) Math.max(0, Math.round(Math.min(estimate, registered)));
        double recommendedKg = attendanceEstimate * kgPerStudent * SAFETY_BUFFER;
        double expectedWasteKg = recommendedKg * RESIDUAL_WASTE_RATE
                + Math.max(0, recommendedKg - attendanceEstimate * kgPerStudent);
        double reduction = baselineKg <= 0 ? 0 : (baselineKg - recommendedKg) / baselineKg * 100;

        // A plus or minus 8% band reflects how far the rule of thumb has been out historically.
        int rangeLow = (int) Math.round(attendanceEstimate * 0.92);
        int rangeHigh = (int) Math.round(attendanceEstimate * 1.08);

        return new Estimate(attendanceEstimate, recommendedKg, expectedWasteKg, baselineKg, reduction,
                riskFor(recommendedKg, expectedWasteKg), PredictionSource.FALLBACK,
                "Estimated without the model: the prediction service is unavailable.",
                rangeLow, rangeHigh, request, factors);
    }

    private static double eventMultiplier(EventType eventType) {
        if (eventType == null) {
            return 1;
        }
        return switch (eventType) {
            case HOLIDAY, BREAK -> 0.6;
            case EXAM -> 0.9;
            case FEST -> 1.1;
            case NONE -> 1;
        };
    }

    private static double weatherMultiplier(Weather weather) {
        if (weather == null) {
            return 1;
        }
        return switch (weather) {
            case RAINY -> 0.95;
            case HOT -> 0.97;
            case COLD -> 1.02;
            case SUNNY, CLOUDY -> 1;
        };
    }

    private static Risk riskFor(double recommendedKg, double expectedWasteKg) {
        if (recommendedKg <= 0) {
            return Risk.UNKNOWN;
        }
        double share = expectedWasteKg / recommendedKg;
        if (share < 0.05) {
            return Risk.LOW;
        }
        return share < 0.12 ? Risk.MEDIUM : Risk.HIGH;
    }

    private static Risk parseRisk(String value) {
        if (value == null) {
            return Risk.UNKNOWN;
        }
        try {
            return Risk.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException exception) {
            return Risk.UNKNOWN;
        }
    }

    private int previousAttendanceFor(Meal meal) {
        List<Meal> earlier = meals.findPrevious(meal.getMess().getId(), meal.getMealType(),
                meal.getMealDate());
        for (Meal candidate : earlier.size() > 10 ? earlier.subList(0, 10) : earlier) {
            Optional<FoodConsumption> served = consumption.findByMealId(candidate.getId());
            if (served.isPresent()) {
                return served.get().getStudentsServed();
            }
        }
        return 0;
    }

    /** Average rating of the dishes on the menu, on a 0-1 scale, defaulting to neutral. */
    private double menuPopularityFor(Meal meal, List<Long> menuOverride) {
        List<Long> foodItemIds = menuOverride;
        if (foodItemIds == null) {
            foodItemIds = menus.findByMealId(meal.getId())
                    .map(Menu::getId)
                    .map(menuItems::findForMenu)
                    .orElse(List.of())
                    .stream()
                    .map(item -> item.getFoodItem().getId())
                    .toList();
        }
        if (foodItemIds.isEmpty()) {
            return 0.6;
        }
        List<Meal> recent = meals.findPrevious(meal.getMess().getId(), meal.getMealType(),
                meal.getMealDate());
        List<Long> recentIds = recent.size() > 60 ? recent.subList(0, 60).stream().map(Meal::getId).toList()
                : recent.stream().map(Meal::getId).toList();
        if (recentIds.isEmpty()) {
            return 0.6;
        }
        Double average = feedback.averageRating(recentIds);
        return average == null ? 0.6 : Math.min(1, Math.max(0, average / 5));
    }

    private List<FactorDto> readFactors(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return List.of(objectMapper.readValue(json, FactorDto[].class));
        } catch (JsonProcessingException exception) {
            LOG.debug("Stored prediction factors could not be read back", exception);
            return List.of();
        }
    }

    private String toJson(Object value) {
        try {
            String json = objectMapper.writeValueAsString(value);
            // The column holds 4000 characters; a longer payload is dropped rather than truncated
            // into invalid JSON that would fail to parse on the way back out.
            return json.length() > 4000 ? null : json;
        } catch (JsonProcessingException exception) {
            return null;
        }
    }

    private static BigDecimal scale(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    private static double round(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private static double round(BigDecimal value) {
        return value == null ? 0 : value.doubleValue();
    }
}
