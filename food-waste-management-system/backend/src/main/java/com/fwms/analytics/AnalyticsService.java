package com.fwms.analytics;

import com.fwms.analytics.AnalyticsDtos.AttendancePoint;
import com.fwms.analytics.AnalyticsDtos.HeatmapCell;
import com.fwms.analytics.AnalyticsDtos.ImpactDto;
import com.fwms.analytics.AnalyticsDtos.LeaderboardEntry;
import com.fwms.analytics.AnalyticsDtos.MenuRecommendation;
import com.fwms.analytics.AnalyticsDtos.MonthlyTrendPoint;
import com.fwms.analytics.AnalyticsDtos.OverviewDto;
import com.fwms.analytics.AnalyticsDtos.TopWastedDish;
import com.fwms.analytics.AnalyticsDtos.TrendPoint;
import com.fwms.analytics.AnalyticsDtos.WasteSplitDto;
import com.fwms.feedback.FeedbackRepository;
import com.fwms.meal.Meal;
import com.fwms.meal.MealRepository;
import com.fwms.mess.Mess;
import com.fwms.mess.MessRepository;
import com.fwms.operations.DailyFoodPreparationRepository;
import com.fwms.operations.FoodConsumption;
import com.fwms.operations.FoodConsumptionRepository;
import com.fwms.operations.FoodWasteRepository;
import com.fwms.operations.MealAggregates.BookingsByMeal;
import com.fwms.operations.MealAggregates.PreparedByMeal;
import com.fwms.operations.MealAggregates.RatingByDish;
import com.fwms.operations.MealAggregates.WasteByDish;
import com.fwms.operations.MealAggregates.WasteByMeal;
import com.fwms.operations.MealAggregates.WasteByType;
import com.fwms.operations.MealAttendanceRepository;
import com.fwms.operations.WasteType;
import com.fwms.prediction.Prediction;
import com.fwms.prediction.PredictionRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Every number the dashboards show, derived from the measured rows rather than stored. */
@Service
@Transactional(readOnly = true)
public class AnalyticsService {

    /** Hibernate and MySQL both dislike very long IN lists, so parameters are sent in chunks. */
    private static final int IN_CHUNK = 900;

    private final MealRepository meals;
    private final MessRepository messes;
    private final DailyFoodPreparationRepository preparation;
    private final FoodConsumptionRepository consumption;
    private final FoodWasteRepository waste;
    private final MealAttendanceRepository attendance;
    private final PredictionRepository predictions;
    private final FeedbackRepository feedback;

    private final LocalDate goLiveDate;
    private final double co2eFactor;
    private final double kgPerMeal;

    public AnalyticsService(MealRepository meals,
                            MessRepository messes,
                            DailyFoodPreparationRepository preparation,
                            FoodConsumptionRepository consumption,
                            FoodWasteRepository waste,
                            MealAttendanceRepository attendance,
                            PredictionRepository predictions,
                            FeedbackRepository feedback,
                            @Value("${fwms.go-live-date}") String goLiveDate,
                            @Value("${fwms.impact.co2e-factor-kg-per-kg:2.5}") double co2eFactor,
                            @Value("${fwms.impact.kg-per-meal:0.4}") double kgPerMeal) {
        this.meals = meals;
        this.messes = messes;
        this.preparation = preparation;
        this.consumption = consumption;
        this.waste = waste;
        this.attendance = attendance;
        this.predictions = predictions;
        this.feedback = feedback;
        this.goLiveDate = LocalDate.parse(goLiveDate);
        this.co2eFactor = co2eFactor;
        this.kgPerMeal = kgPerMeal;
    }

    // ---- Window loading ----

    List<Meal> mealsIn(Collection<Long> messIds, LocalDate from, LocalDate to) {
        List<Meal> found = new ArrayList<>();
        for (Long messId : messIds) {
            found.addAll(meals.findByMessIdAndMealDateBetweenOrderByMealDateAscMealTypeAsc(messId, from, to));
        }
        return found;
    }

    /** Joins the measured quantities onto a set of meals with a fixed number of queries. */
    List<MealMetrics> metricsFor(List<Meal> window) {
        if (window.isEmpty()) {
            return List.of();
        }
        List<Long> mealIds = window.stream().map(Meal::getId).toList();

        Map<Long, Double> preparedByMeal = new HashMap<>();
        for (PreparedByMeal row : inChunks(mealIds, preparation::sumByMeals)) {
            preparedByMeal.put(row.mealId(), toDouble(row.preparedKg()));
        }
        Map<Long, Double> wasteByMeal = new HashMap<>();
        for (WasteByMeal row : inChunks(mealIds, waste::sumByMeals)) {
            wasteByMeal.put(row.mealId(), toDouble(row.wasteKg()));
        }
        Map<Long, FoodConsumption> served = new HashMap<>();
        for (FoodConsumption row : inChunks(mealIds, consumption::findByMealIdIn)) {
            served.put(row.getMeal().getId(), row);
        }
        Map<Long, Long> bookings = new HashMap<>();
        for (BookingsByMeal row : inChunks(mealIds, attendance::countBookings)) {
            bookings.put(row.mealId(), row.bookings());
        }

        List<MealMetrics> rows = new ArrayList<>(window.size());
        for (Meal meal : window) {
            FoodConsumption service = served.get(meal.getId());
            Long booked = bookings.get(meal.getId());
            rows.add(new MealMetrics(
                    meal.getId(),
                    meal.getMess().getId(),
                    meal.getMealDate(),
                    meal.getMealType(),
                    meal.getRegisteredStudents() == null ? 0 : meal.getRegisteredStudents(),
                    preparedByMeal.getOrDefault(meal.getId(), 0d),
                    service == null ? 0d : toDouble(service.getServedQtyKg()),
                    wasteByMeal.getOrDefault(meal.getId(), 0d),
                    service == null ? null : service.getStudentsServed(),
                    booked == null ? null : booked.intValue()));
        }
        return rows;
    }

    // ---- Headline figures ----

    public OverviewDto overview(Collection<Long> messIds, LocalDate from, LocalDate to) {
        return overview(messIds, from, to, impact(messIds));
    }

    /**
     * The same figures, with the impact block handed in. The impact numbers cover all history, so a
     * caller that wants several overviews at once (the admin dashboard asks for one per mess and one
     * combined) aggregates the history once with {@link #history} and passes the result in, instead
     * of making every overview re-read years of meals.
     */
    public OverviewDto overview(Collection<Long> messIds, LocalDate from, LocalDate to, ImpactDto impact) {
        List<MealMetrics> rows = metricsFor(mealsIn(messIds, from, to));
        return overviewOf(rows, costPerKgByMess(), impact);
    }

    private OverviewDto overviewOf(List<MealMetrics> rows, Map<Long, Double> costPerKg, ImpactDto impact) {
        double prepared = rows.stream().mapToDouble(MealMetrics::preparedKg).sum();
        double servedKg = rows.stream().mapToDouble(MealMetrics::servedKg).sum();
        double wasted = rows.stream().mapToDouble(MealMetrics::wasteKg).sum();
        double cost = rows.stream()
                .mapToDouble(row -> row.wasteKg() * costPerKg.getOrDefault(row.messId(), 0d))
                .sum();
        return new OverviewDto(
                round(prepared),
                round(servedKg),
                round(wasted),
                round(prepared <= 0 ? 0 : wasted / prepared * 100),
                round(cost),
                impact.wasteReductionPercent(),
                impact.wastePerStudentBeforeKg(),
                impact.wastePerStudentAfterKg());
    }

    public AnalyticsDtos.OverviewComparisonDto overviewComparison(Collection<Long> messIds,
                                                                  LocalDate from,
                                                                  LocalDate to) {
        long days = Math.max(1, java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1);
        LocalDate previousTo = from.minusDays(1);
        LocalDate previousFrom = previousTo.minusDays(days - 1);

        Map<Long, Double> costPerKg = costPerKgByMess();
        ImpactDto impact = impact(messIds);
        List<MealMetrics> current = metricsFor(mealsIn(messIds, from, to));
        List<MealMetrics> previous = metricsFor(mealsIn(messIds, previousFrom, previousTo));

        // One point per day, so the sparkline keeps its shape over any range length.
        Map<LocalDate, Double> byDay = new LinkedHashMap<>();
        for (MealMetrics row : current) {
            byDay.merge(row.mealDate(), row.wasteKg(), Double::sum);
        }
        List<TrendPoint> series = byDay.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> new TrendPoint(entry.getKey().toString(), round(entry.getValue())))
                .toList();

        return new AnalyticsDtos.OverviewComparisonDto(
                overviewOf(current, costPerKg, impact),
                overviewOf(previous, costPerKg, impact),
                series,
                impact);
    }

    public List<MonthlyTrendPoint> monthlyTrend(Collection<Long> messIds, LocalDate from, LocalDate to) {
        List<MealMetrics> rows = metricsFor(mealsIn(messIds, from, to));
        Map<Long, Double> costPerKg = costPerKgByMess();

        Map<YearMonth, double[]> byMonth = new LinkedHashMap<>();
        for (MealMetrics row : rows) {
            double[] totals = byMonth.computeIfAbsent(YearMonth.from(row.mealDate()), key -> new double[2]);
            totals[0] += row.wasteKg();
            totals[1] += row.wasteKg() * costPerKg.getOrDefault(row.messId(), 0d);
        }
        return byMonth.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> new MonthlyTrendPoint(entry.getKey().toString(),
                        round(entry.getValue()[0]), round(entry.getValue()[1])))
                .toList();
    }

    public WasteSplitDto wasteSplit(Collection<Long> messIds, LocalDate from, LocalDate to) {
        List<Long> mealIds = mealsIn(messIds, from, to).stream().map(Meal::getId).toList();
        if (mealIds.isEmpty()) {
            return new WasteSplitDto(0, 0);
        }
        Map<WasteType, Double> byType = new HashMap<>();
        for (WasteByType row : inChunks(mealIds, waste::sumByType)) {
            byType.merge(row.wasteType(), toDouble(row.wasteKg()), Double::sum);
        }
        // Spoilage is kitchen-side loss, so it joins the leftover figure the UI shows.
        double kitchen = byType.getOrDefault(WasteType.KITCHEN_LEFTOVER, 0d)
                + byType.getOrDefault(WasteType.SPOILAGE, 0d);
        return new WasteSplitDto(round(kitchen), round(byType.getOrDefault(WasteType.PLATE_WASTE, 0d)));
    }

    public List<HeatmapCell> heatmap(Collection<Long> messIds, LocalDate from, LocalDate to) {
        List<MealMetrics> rows = metricsFor(mealsIn(messIds, from, to));
        Map<String, double[]> buckets = new LinkedHashMap<>();
        for (MealMetrics row : rows) {
            String key = row.mealDate().getDayOfWeek().name() + "|" + row.mealType().name();
            double[] bucket = buckets.computeIfAbsent(key, k -> new double[2]);
            bucket[0] += row.wastePercent();
            bucket[1]++;
        }
        List<HeatmapCell> cells = new ArrayList<>();
        for (DayOfWeek day : DayOfWeek.values()) {
            for (com.fwms.meal.MealType mealType : com.fwms.meal.MealType.values()) {
                double[] bucket = buckets.get(day.name() + "|" + mealType.name());
                double average = bucket == null || bucket[1] == 0 ? 0 : bucket[0] / bucket[1];
                cells.add(new HeatmapCell(
                        day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                        mealType.name(),
                        round(average)));
            }
        }
        return cells;
    }

    public List<TopWastedDish> topWastedDishes(Collection<Long> messIds, LocalDate from, LocalDate to) {
        List<Long> mealIds = mealsIn(messIds, from, to).stream().map(Meal::getId).toList();
        if (mealIds.isEmpty()) {
            return List.of();
        }
        long days = Math.max(1, java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1);
        LocalDate midpoint = from.plusDays(days / 2);
        List<Long> earlier = mealsIn(messIds, from, midpoint.minusDays(1)).stream().map(Meal::getId).toList();
        List<Long> later = mealsIn(messIds, midpoint, to).stream().map(Meal::getId).toList();

        Map<Long, Double> earlierByDish = sumDish(earlier);
        Map<Long, Double> laterByDish = sumDish(later);

        Map<Long, Double> total = new HashMap<>();
        Map<Long, String> names = new HashMap<>();
        for (WasteByDish row : inChunks(mealIds, waste::sumByDish)) {
            total.merge(row.foodItemId(), toDouble(row.wasteKg()), Double::sum);
            names.put(row.foodItemId(), row.dish());
        }

        return total.entrySet().stream()
                .sorted(Map.Entry.<Long, Double>comparingByValue().reversed())
                .limit(10)
                .map(entry -> {
                    double before = earlierByDish.getOrDefault(entry.getKey(), 0d);
                    double after = laterByDish.getOrDefault(entry.getKey(), 0d);
                    String trend = after > before * 1.05 ? "up" : after < before * 0.95 ? "down" : "flat";
                    return new TopWastedDish(names.get(entry.getKey()), round(entry.getValue()), trend);
                })
                .toList();
    }

    private Map<Long, Double> sumDish(List<Long> mealIds) {
        Map<Long, Double> byDish = new HashMap<>();
        if (mealIds.isEmpty()) {
            return byDish;
        }
        for (WasteByDish row : inChunks(mealIds, waste::sumByDish)) {
            byDish.merge(row.foodItemId(), toDouble(row.wasteKg()), Double::sum);
        }
        return byDish;
    }

    public List<AttendancePoint> predictedVsActual(Collection<Long> messIds, LocalDate from, LocalDate to) {
        List<Meal> window = mealsIn(messIds, from, to);
        if (window.isEmpty()) {
            return List.of();
        }
        List<Long> mealIds = window.stream().map(Meal::getId).toList();

        // Several predictions can exist per meal; the query orders newest first, so the first wins.
        Map<Long, Prediction> latest = new HashMap<>();
        for (Prediction prediction : inChunks(mealIds, predictions::findForMeals)) {
            latest.putIfAbsent(prediction.getMeal().getId(), prediction);
        }
        Map<Long, FoodConsumption> served = new HashMap<>();
        for (FoodConsumption row : inChunks(mealIds, consumption::findByMealIdIn)) {
            served.put(row.getMeal().getId(), row);
        }

        List<AttendancePoint> points = new ArrayList<>();
        for (Meal meal : window) {
            Prediction prediction = latest.get(meal.getId());
            FoodConsumption service = served.get(meal.getId());
            if (prediction == null || service == null) {
                continue;
            }
            points.add(new AttendancePoint(
                    meal.getMealDate().toString(),
                    meal.getMealType().name(),
                    prediction.getPredictedAttendance(),
                    service.getStudentsServed()));
        }
        return points;
    }

    public List<MenuRecommendation> recommendations(Collection<Long> messIds, LocalDate from, LocalDate to) {
        List<Meal> window = mealsIn(messIds, from, to);
        if (window.isEmpty()) {
            return List.of();
        }
        List<Long> mealIds = window.stream().map(Meal::getId).toList();

        Map<Long, Double> wasteByDish = sumDish(mealIds);
        Map<Long, String> names = new HashMap<>();
        for (WasteByDish row : inChunks(mealIds, waste::sumByDish)) {
            names.put(row.foodItemId(), row.dish());
        }
        Map<Long, RatingByDish> ratings = new HashMap<>();
        for (RatingByDish row : inChunks(mealIds, feedback::averageRatingByDish)) {
            ratings.put(row.foodItemId(), row);
        }
        double totalWaste = wasteByDish.values().stream().mapToDouble(Double::doubleValue).sum();

        List<MenuRecommendation> out = new ArrayList<>();
        for (Map.Entry<Long, Double> entry : wasteByDish.entrySet()) {
            RatingByDish rating = ratings.get(entry.getKey());
            double average = rating == null || rating.avgRating() == null ? 0 : rating.avgRating();
            double share = totalWaste <= 0 ? 0 : entry.getValue() / totalWaste * 100;
            String suggestion;
            if (average > 0 && average < 3 && share > 5) {
                suggestion = "Wasted often and rated poorly. Consider replacing it or halving the batch.";
            } else if (share > 8) {
                suggestion = "A large share of waste. Cook to the forecast rather than to capacity.";
            } else if (average >= 4) {
                suggestion = "Popular and efficient. Keep it in rotation.";
            } else {
                continue;
            }
            out.add(new MenuRecommendation(names.get(entry.getKey()), "ALL", round(average), round(share),
                    suggestion));
        }
        out.sort(Comparator.comparingDouble(MenuRecommendation::wastePercent).reversed());
        return out.size() > 8 ? out.subList(0, 8) : out;
    }

    // ---- Sustainability impact ----

    /**
     * Every measured meal these messes have ever recorded, split at the go-live date. Reading this is
     * the most expensive thing the dashboards do, so it is a value a caller can hold and reuse: ask
     * for it once per request and derive each mess's impact from it with {@link #impactOf(History, Long)}.
     */
    public record History(List<MealMetrics> before, List<MealMetrics> after) {

        /** The same history narrowed to one mess, without going back to the database. */
        History forMess(Long messId) {
            return new History(onlyMess(before, messId), onlyMess(after, messId));
        }

        private static List<MealMetrics> onlyMess(List<MealMetrics> rows, Long messId) {
            return rows.stream().filter(row -> messId.equals(row.messId())).toList();
        }
    }

    public History history(Collection<Long> messIds) {
        return new History(
                metricsFor(mealsIn(messIds, goLiveDate.minusYears(5), goLiveDate.minusDays(1))),
                metricsFor(mealsIn(messIds, goLiveDate, LocalDate.now())));
    }

    public ImpactDto impact(Collection<Long> messIds) {
        return impactOf(history(messIds));
    }

    /** One mess's impact, taken from a history already in memory. */
    public ImpactDto impactOf(History history, Long messId) {
        return impactOf(history.forMess(messId));
    }

    public ImpactDto impactOf(History history) {
        double beforePerStudent = wastePerStudent(history.before());
        double afterPerStudent = wastePerStudent(history.after());

        long studentsAfter = history.after().stream()
                .filter(MealMetrics::hasService)
                .mapToLong(row -> row.studentsServed() == null ? 0 : row.studentsServed())
                .sum();

        double reduction = beforePerStudent <= 0 ? 0 : (beforePerStudent - afterPerStudent) / beforePerStudent * 100;
        double foodSaved = Math.max(0, (beforePerStudent - afterPerStudent) * studentsAfter);
        double averageCost = costPerKgByMess().values().stream()
                .mapToDouble(Double::doubleValue).average().orElse(0);

        return new ImpactDto(
                goLiveDate.toString(),
                round(beforePerStudent),
                round(afterPerStudent),
                round(reduction),
                round(foodSaved),
                round(foodSaved * co2eFactor),
                co2eFactor,
                Math.floor(foodSaved / kgPerMeal),
                round(foodSaved * averageCost));
    }

    private double wastePerStudent(List<MealMetrics> rows) {
        double totalWaste = 0;
        long students = 0;
        for (MealMetrics row : rows) {
            if (!row.hasService()) {
                continue;
            }
            totalWaste += row.wasteKg();
            students += row.studentsServed() == null ? 0 : row.studentsServed();
        }
        return students <= 0 ? 0 : totalWaste / students;
    }

    public List<LeaderboardEntry> leaderboard() {
        LocalDate today = LocalDate.now();
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate previousStart = monthStart.minusMonths(1);

        List<Mess> active = messes.findByActiveTrueOrderByNameAsc();
        List<LeaderboardEntry> entries = new ArrayList<>();
        for (Mess mess : active) {
            double thisMonth = wastePerStudent(metricsFor(mealsIn(List.of(mess.getId()), monthStart, today)));
            double lastMonth = wastePerStudent(
                    metricsFor(mealsIn(List.of(mess.getId()), previousStart, monthStart.minusDays(1))));
            double change = lastMonth <= 0 ? 0 : (thisMonth - lastMonth) / lastMonth * 100;
            entries.add(new LeaderboardEntry(mess.getId(), mess.getName(), 0, round(thisMonth), round(change)));
        }
        // Least waste per student ranks first.
        entries.sort(Comparator.comparingDouble(LeaderboardEntry::plateWastePerStudentKg));

        List<LeaderboardEntry> ranked = new ArrayList<>(entries.size());
        for (int i = 0; i < entries.size(); i++) {
            LeaderboardEntry entry = entries.get(i);
            ranked.add(new LeaderboardEntry(entry.messId(), entry.messName(), i + 1,
                    entry.plateWastePerStudentKg(), entry.changeVsLastMonthPercent()));
        }
        return ranked;
    }

    public Map<Long, Double> costPerKgByMess() {
        Map<Long, Double> costs = new HashMap<>();
        for (Mess mess : messes.findAll()) {
            costs.put(mess.getId(), toDouble(mess.getCostPerKg()));
        }
        return costs;
    }

    // ---- Helpers ----

    private <T> List<T> inChunks(List<Long> ids, Function<List<Long>, List<T>> query) {
        if (ids.size() <= IN_CHUNK) {
            return query.apply(ids);
        }
        List<T> all = new ArrayList<>();
        for (int start = 0; start < ids.size(); start += IN_CHUNK) {
            all.addAll(query.apply(ids.subList(start, Math.min(start + IN_CHUNK, ids.size()))));
        }
        return all;
    }

    static double toDouble(BigDecimal value) {
        return value == null ? 0 : value.doubleValue();
    }

    static double round(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
