package com.fwms.manager;

import com.fwms.catalog.FoodItem;
import com.fwms.common.BusinessRuleException;
import com.fwms.common.NotFoundException;
import com.fwms.manager.ManagerDtos.DailyEntryRequest;
import com.fwms.manager.ManagerDtos.DailyEntryResult;
import com.fwms.meal.Meal;
import com.fwms.meal.MealRepository;
import com.fwms.menu.Menu;
import com.fwms.menu.MenuItem;
import com.fwms.menu.MenuItemRepository;
import com.fwms.menu.MenuRepository;
import com.fwms.operations.DailyFoodPreparation;
import com.fwms.operations.DailyFoodPreparationRepository;
import com.fwms.operations.FoodConsumption;
import com.fwms.operations.FoodConsumptionRepository;
import com.fwms.operations.FoodWaste;
import com.fwms.operations.FoodWasteRepository;
import com.fwms.operations.MealAttendanceRepository;
import com.fwms.operations.WasteType;
import com.fwms.prediction.Prediction;
import com.fwms.prediction.PredictionRepository;
import com.fwms.user.User;
import com.fwms.user.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records what actually happened at a meal: cooked, served and wasted. This is the one write the
 * whole system depends on, because every chart and every future forecast reads these three numbers.
 */
@Service
@Transactional(readOnly = true)
public class DailyEntryService {

    private final MealRepository meals;
    private final MenuRepository menus;
    private final MenuItemRepository menuItems;
    private final DailyFoodPreparationRepository preparations;
    private final FoodConsumptionRepository consumption;
    private final FoodWasteRepository wastes;
    private final MealAttendanceRepository attendance;
    private final PredictionRepository predictions;
    private final UserRepository users;

    public DailyEntryService(MealRepository meals,
                            MenuRepository menus,
                            MenuItemRepository menuItems,
                            DailyFoodPreparationRepository preparations,
                            FoodConsumptionRepository consumption,
                            FoodWasteRepository wastes,
                            MealAttendanceRepository attendance,
                            PredictionRepository predictions,
                            UserRepository users) {
        this.meals = meals;
        this.menus = menus;
        this.menuItems = menuItems;
        this.preparations = preparations;
        this.consumption = consumption;
        this.wastes = wastes;
        this.attendance = attendance;
        this.predictions = predictions;
        this.users = users;
    }

    @Transactional
    public DailyEntryResult submit(DailyEntryRequest request, Long messId, Long actorUserId) {
        if (request.mealId() == null) {
            throw new BusinessRuleException("Choose the meal this entry is for.");
        }
        Meal meal = meals.findById(request.mealId())
                .orElseThrow(() -> new NotFoundException("That meal does not exist."));
        if (messId != null && !meal.getMess().getId().equals(messId)) {
            throw new BusinessRuleException("That meal belongs to another mess.");
        }
        validate(request);

        List<FoodItem> dishes = dishesFor(meal);
        User actor = actorUserId == null ? null : users.findById(actorUserId).orElse(null);

        // Re-submitting the form corrects the day rather than adding a second set of numbers,
        // so every row for this meal is replaced.
        preparations.deleteByMealId(meal.getId());
        wastes.deleteByMealId(meal.getId());
        preparations.flush();
        wastes.flush();

        savePreparation(meal, dishes, request.preparedKg(), actor);
        saveConsumption(meal, request, actor);
        saveWaste(meal, request, actor);

        Prediction latest = predictions.findFirstByMealIdOrderByCreatedAtDescIdDesc(meal.getId()).orElse(null);
        double wasteKg = request.leftoverKg() + request.plateWasteKg();
        return new DailyEntryResult(
                meal.getId(),
                meal.getMealDate().toString(),
                meal.getMealType().name(),
                round(request.preparedKg()),
                round(request.servedKg()),
                round(wasteKg),
                request.studentsServed(),
                latest == null ? null : latest.getPredictedAttendance(),
                latest == null ? null : latest.getWasteRisk().name());
    }

    private void validate(DailyEntryRequest request) {
        if (request.preparedKg() <= 0) {
            throw new BusinessRuleException("Cooked quantity has to be more than zero.");
        }
        if (request.studentsServed() < 0 || request.servedKg() < 0
                || request.leftoverKg() < 0 || request.plateWasteKg() < 0) {
            throw new BusinessRuleException("Quantities cannot be negative.");
        }
        double accounted = request.servedKg() + request.leftoverKg();
        // Plate waste comes out of what was served, so it is not added again here. A small
        // tolerance covers rounding on the kitchen scale.
        if (accounted > request.preparedKg() + 0.5) {
            throw new BusinessRuleException(
                    "Served plus leftover is more than what was cooked. Check the numbers.");
        }
        if (request.plateWasteKg() > request.servedKg() + 0.5) {
            throw new BusinessRuleException("Plate waste cannot be more than what was served.");
        }
    }

    private List<FoodItem> dishesFor(Meal meal) {
        List<FoodItem> dishes = menus.findByMealId(meal.getId())
                .map(Menu::getId)
                .map(menuItems::findForMenu)
                .orElse(List.of())
                .stream()
                .map(MenuItem::getFoodItem)
                .toList();
        if (dishes.isEmpty()) {
            throw new BusinessRuleException(
                    "Set the menu for this meal before recording what was cooked.");
        }
        return dishes;
    }

    /**
     * The form collects one total for the meal, but the table stores a row per dish because that
     * is what per-dish analytics needs. The total is split evenly, and the last dish absorbs the
     * rounding so the rows always add back to the number the manager typed.
     */
    private void savePreparation(Meal meal, List<FoodItem> dishes, double totalKg, User actor) {
        BigDecimal total = BigDecimal.valueOf(totalKg).setScale(2, RoundingMode.HALF_UP);
        BigDecimal share = total.divide(BigDecimal.valueOf(dishes.size()), 2, RoundingMode.DOWN);
        List<DailyFoodPreparation> rows = new ArrayList<>(dishes.size());
        BigDecimal assigned = BigDecimal.ZERO;
        for (int index = 0; index < dishes.size(); index++) {
            boolean last = index == dishes.size() - 1;
            BigDecimal quantity = last ? total.subtract(assigned) : share;
            assigned = assigned.add(quantity);
            DailyFoodPreparation row = new DailyFoodPreparation();
            row.setMeal(meal);
            row.setFoodItem(dishes.get(index));
            row.setPreparedQtyKg(quantity);
            row.setRecordedBy(actor);
            rows.add(row);
        }
        preparations.saveAll(rows);
    }

    private void saveConsumption(Meal meal, DailyEntryRequest request, User actor) {
        FoodConsumption row = consumption.findByMealId(meal.getId()).orElseGet(FoodConsumption::new);
        row.setMeal(meal);
        row.setStudentsServed(request.studentsServed());
        row.setBookingsCount((int) attendance.countByMealIdAndWillAttendTrue(meal.getId()));
        row.setServedQtyKg(BigDecimal.valueOf(request.servedKg()).setScale(2, RoundingMode.HALF_UP));
        row.setRecordedBy(actor);
        consumption.save(row);
    }

    private void saveWaste(Meal meal, DailyEntryRequest request, User actor) {
        List<FoodWaste> rows = new ArrayList<>(2);
        if (request.leftoverKg() > 0) {
            rows.add(waste(meal, WasteType.KITCHEN_LEFTOVER, request.leftoverKg(), actor));
        }
        if (request.plateWasteKg() > 0) {
            rows.add(waste(meal, WasteType.PLATE_WASTE, request.plateWasteKg(), actor));
        }
        if (!rows.isEmpty()) {
            wastes.saveAll(rows);
        }
    }

    private FoodWaste waste(Meal meal, WasteType type, double quantityKg, User actor) {
        FoodWaste row = new FoodWaste();
        row.setMeal(meal);
        row.setWasteType(type);
        row.setQuantityKg(BigDecimal.valueOf(quantityKg).setScale(2, RoundingMode.HALF_UP));
        row.setRecordedBy(actor);
        return row;
    }

    private static double round(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
