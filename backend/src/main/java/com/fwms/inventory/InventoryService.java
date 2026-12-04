package com.fwms.inventory;

import com.fwms.catalog.FoodItemIngredient;
import com.fwms.catalog.FoodItemIngredientRepository;
import com.fwms.common.BusinessRuleException;
import com.fwms.common.NotFoundException;
import com.fwms.inventory.InventoryDtos.ForecastItem;
import com.fwms.inventory.InventoryDtos.IngredientProjection;
import com.fwms.inventory.InventoryDtos.InventoryDto;
import com.fwms.inventory.InventoryDtos.ProjectionPoint;
import com.fwms.meal.Meal;
import com.fwms.meal.MealRepository;
import com.fwms.menu.Menu;
import com.fwms.menu.MenuItem;
import com.fwms.menu.MenuItemRepository;
import com.fwms.menu.MenuRepository;
import com.fwms.prediction.Prediction;
import com.fwms.prediction.PredictionRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stock, and what the coming week will consume. The need is derived by exploding each planned menu
 * into its ingredients and multiplying by the attendance the forecast expects, which is why a
 * better forecast also means less over-ordering.
 */
@Service
@Transactional(readOnly = true)
public class InventoryService {

    private static final int HORIZON_DAYS = 7;

    /** Used when a meal has no forecast yet: most registered students do not turn up. */
    private static final double ASSUMED_TURNOUT = 0.75;

    private final InventoryRepository inventory;
    private final MealRepository meals;
    private final MenuRepository menus;
    private final MenuItemRepository menuItems;
    private final FoodItemIngredientRepository recipes;
    private final PredictionRepository predictions;

    public InventoryService(InventoryRepository inventory,
                            MealRepository meals,
                            MenuRepository menus,
                            MenuItemRepository menuItems,
                            FoodItemIngredientRepository recipes,
                            PredictionRepository predictions) {
        this.inventory = inventory;
        this.meals = meals;
        this.menus = menus;
        this.menuItems = menuItems;
        this.recipes = recipes;
        this.predictions = predictions;
    }

    public List<InventoryDto> list(Long messId) {
        Map<Long, Double> perStudent = perStudentByIngredient();
        return inventory.findForMess(messId).stream()
                .map(row -> new InventoryDto(
                        row.getId(),
                        row.getIngredient().getName(),
                        row.getIngredient().getUnit(),
                        toDouble(row.getCurrentStock()),
                        toDouble(row.getReorderLevel()),
                        round(perStudent.getOrDefault(row.getIngredient().getId(), 0d))))
                .toList();
    }

    @Transactional
    public InventoryDto addStock(Long messId, Long inventoryId, double quantity) {
        if (quantity <= 0) {
            throw new BusinessRuleException("The quantity received must be greater than zero.");
        }
        Inventory row = inventory.findByIdAndMessId(inventoryId, messId)
                .orElseThrow(() -> new NotFoundException("That inventory line does not exist."));
        row.setCurrentStock(row.getCurrentStock().add(BigDecimal.valueOf(quantity)));
        Inventory saved = inventory.save(row);

        Map<Long, Double> perStudent = perStudentByIngredient();
        return new InventoryDto(
                saved.getId(),
                saved.getIngredient().getName(),
                saved.getIngredient().getUnit(),
                toDouble(saved.getCurrentStock()),
                toDouble(saved.getReorderLevel()),
                round(perStudent.getOrDefault(saved.getIngredient().getId(), 0d)));
    }

    public List<ForecastItem> forecast(Long messId) {
        Map<Long, Double> need = needByIngredient(messId, HORIZON_DAYS);
        List<ForecastItem> out = new ArrayList<>();
        for (Inventory row : inventory.findForMess(messId)) {
            double weekNeed = need.getOrDefault(row.getIngredient().getId(), 0d);
            double stock = toDouble(row.getCurrentStock());
            double reorderLevel = toDouble(row.getReorderLevel());
            double dailyNeed = weekNeed / HORIZON_DAYS;
            // Order enough to finish the week above the reorder level, never a negative amount.
            double suggested = Math.max(0, weekNeed + reorderLevel - stock);
            out.add(new ForecastItem(
                    row.getId(),
                    row.getIngredient().getName(),
                    row.getIngredient().getUnit(),
                    round(stock),
                    round(reorderLevel),
                    round(weekNeed),
                    round(suggested),
                    stock < reorderLevel,
                    dailyNeed <= 0 ? 999 : round(stock / dailyNeed)));
        }
        return out;
    }

    public List<IngredientProjection> projection(Long messId) {
        Map<Long, Map<LocalDate, Double>> dailyNeed = needByIngredientAndDay(messId, HORIZON_DAYS);
        List<IngredientProjection> out = new ArrayList<>();
        LocalDate today = LocalDate.now();

        for (Inventory row : inventory.findForMess(messId)) {
            Map<LocalDate, Double> byDay = dailyNeed.getOrDefault(row.getIngredient().getId(), Map.of());
            double stock = toDouble(row.getCurrentStock());
            List<ProjectionPoint> points = new ArrayList<>(HORIZON_DAYS + 1);
            points.add(new ProjectionPoint(today.toString(), round(stock)));
            for (int day = 1; day <= HORIZON_DAYS; day++) {
                LocalDate date = today.plusDays(day);
                stock -= byDay.getOrDefault(date, 0d);
                points.add(new ProjectionPoint(date.toString(), round(Math.max(0, stock))));
            }
            out.add(new IngredientProjection(row.getId(), row.getIngredient().getName(),
                    row.getIngredient().getUnit(), points));
        }
        return out;
    }

    public String purchaseListCsv(Long messId) {
        StringBuilder csv = new StringBuilder("ingredient,unit,current_stock,reorder_level,"
                + "next_7_days_need,suggested_order\n");
        for (ForecastItem item : forecast(messId)) {
            if (item.suggestedReorderKg() <= 0) {
                continue;
            }
            csv.append(escape(item.ingredient())).append(',')
                    .append(escape(item.unit())).append(',')
                    .append(item.currentStock()).append(',')
                    .append(item.reorderLevel()).append(',')
                    .append(item.next7DaysNeedKg()).append(',')
                    .append(item.suggestedReorderKg()).append('\n');
        }
        return csv.toString();
    }

    /** Ingredients a dish needs per serving, summed across every dish that uses them. */
    private Map<Long, Double> perStudentByIngredient() {
        Map<Long, Double> perStudent = new HashMap<>();
        for (FoodItemIngredient recipe : recipes.findAll()) {
            perStudent.merge(recipe.getIngredient().getId(), toDouble(recipe.getQtyPerStudent()),
                    Double::sum);
        }
        return perStudent;
    }

    private Map<Long, Double> needByIngredient(Long messId, int days) {
        Map<Long, Double> total = new HashMap<>();
        needByIngredientAndDay(messId, days).forEach((ingredientId, byDay) ->
                total.put(ingredientId, byDay.values().stream().mapToDouble(Double::doubleValue).sum()));
        return total;
    }

    /**
     * Explodes the planned menus for the next {@code days} days into ingredient quantities, day by
     * day, so both the purchase list and the stock projection come from one calculation.
     */
    private Map<Long, Map<LocalDate, Double>> needByIngredientAndDay(Long messId, int days) {
        LocalDate today = LocalDate.now();
        List<Meal> window = meals.findByMessIdAndMealDateBetweenOrderByMealDateAscMealTypeAsc(
                messId, today.plusDays(1), today.plusDays(days));
        if (window.isEmpty()) {
            return Map.of();
        }
        List<Long> mealIds = window.stream().map(Meal::getId).toList();

        Map<Long, Integer> expected = expectedAttendance(window, mealIds);

        Map<Long, Long> mealByMenu = new HashMap<>();
        for (Menu menu : menus.findByMealIdIn(mealIds)) {
            mealByMenu.put(menu.getId(), menu.getMeal().getId());
        }
        if (mealByMenu.isEmpty()) {
            return Map.of();
        }
        Map<Long, LocalDate> dateByMeal = new HashMap<>();
        for (Meal meal : window) {
            dateByMeal.put(meal.getId(), meal.getMealDate());
        }

        // Dish -> its ingredient quantities, fetched once for every dish on the horizon.
        List<MenuItem> items = menuItems.findForMenus(mealByMenu.keySet());
        List<Long> foodItemIds = items.stream().map(item -> item.getFoodItem().getId()).distinct().toList();
        Map<Long, List<FoodItemIngredient>> recipeByDish = new HashMap<>();
        for (FoodItemIngredient recipe : recipes.findForFoodItems(foodItemIds)) {
            recipeByDish.computeIfAbsent(recipe.getFoodItem().getId(), key -> new ArrayList<>())
                    .add(recipe);
        }

        Map<Long, Map<LocalDate, Double>> need = new LinkedHashMap<>();
        for (MenuItem item : items) {
            Long mealId = mealByMenu.get(item.getMenu().getId());
            LocalDate date = dateByMeal.get(mealId);
            int students = expected.getOrDefault(mealId, 0);
            for (FoodItemIngredient recipe : recipeByDish.getOrDefault(item.getFoodItem().getId(),
                    List.of())) {
                need.computeIfAbsent(recipe.getIngredient().getId(), key -> new LinkedHashMap<>())
                        .merge(date, toDouble(recipe.getQtyPerStudent()) * students, Double::sum);
            }
        }
        return need;
    }

    private Map<Long, Integer> expectedAttendance(List<Meal> window, List<Long> mealIds) {
        Map<Long, Integer> expected = new HashMap<>();
        // Newest prediction first, so the first row seen for a meal is the one to use.
        for (Prediction prediction : predictions.findForMeals(mealIds)) {
            expected.putIfAbsent(prediction.getMeal().getId(), prediction.getPredictedAttendance());
        }
        for (Meal meal : window) {
            expected.computeIfAbsent(meal.getId(), key -> (int) Math.round(
                    (meal.getRegisteredStudents() == null ? 0 : meal.getRegisteredStudents())
                            * ASSUMED_TURNOUT));
        }
        return expected;
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.contains(",") || value.contains("\"")
                ? '"' + value.replace("\"", "\"\"") + '"'
                : value;
    }

    private static double toDouble(BigDecimal value) {
        return value == null ? 0 : value.doubleValue();
    }

    private static double round(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
