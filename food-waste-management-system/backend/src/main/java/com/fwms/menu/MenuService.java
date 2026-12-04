package com.fwms.menu;

import com.fwms.catalog.FoodItem;
import com.fwms.catalog.FoodItemRepository;
import com.fwms.common.BusinessRuleException;
import com.fwms.common.NotFoundException;
import com.fwms.manager.ManagerDtos.FoodItemOption;
import com.fwms.manager.ManagerDtos.MenuDto;
import com.fwms.manager.ManagerDtos.MenuImpactResponse;
import com.fwms.meal.Meal;
import com.fwms.meal.MealRepository;
import com.fwms.prediction.PredictionService;
import com.fwms.user.User;
import com.fwms.feedback.FeedbackRepository;
import com.fwms.operations.MealAggregates.RatingByDish;
import com.fwms.user.UserRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads and replaces the planned dishes for a meal, and previews what a change would cost. */
@Service
@Transactional(readOnly = true)
public class MenuService {

    private final MealRepository meals;
    private final MenuRepository menus;
    private final MenuItemRepository menuItems;
    private final FoodItemRepository foodItems;
    private final UserRepository users;
    private final FeedbackRepository feedback;
    private final PredictionService predictionService;

    public MenuService(MealRepository meals,
                       MenuRepository menus,
                       MenuItemRepository menuItems,
                       FoodItemRepository foodItems,
                       UserRepository users,
                       FeedbackRepository feedback,
                       PredictionService predictionService) {
        this.meals = meals;
        this.menus = menus;
        this.menuItems = menuItems;
        this.foodItems = foodItems;
        this.users = users;
        this.feedback = feedback;
        this.predictionService = predictionService;
    }

    /** Default popularity for a dish nobody has rated yet; the same figure the forecast assumes. */
    private static final double DEFAULT_POPULARITY = 0.6;

    /** How far ahead the menu editor and the simulator plan. */
    private static final int UPCOMING_DAYS = 7;

    public List<FoodItemOption> catalogue() {
        Map<Long, Double> popularity = new HashMap<>();
        for (RatingByDish row : feedback.averageRatingPerDish()) {
            if (row.avgRating() != null) {
                // Ratings are 1-5; the forecast works on a 0-1 scale.
                popularity.put(row.foodItemId(),
                        Math.min(1, Math.max(0, row.avgRating() / 5)));
            }
        }
        return foodItems.findByActiveTrueOrderByNameAsc().stream()
                .map(item -> new FoodItemOption(item.getId(), item.getName(),
                        item.getCategory().name(),
                        popularity.getOrDefault(item.getId(), DEFAULT_POPULARITY)))
                .toList();
    }

    /** Today through the next week, which is what the menu editor and the simulator plan over. */
    public List<MenuDto> upcoming(Long messId) {
        LocalDate today = LocalDate.now();
        return forWindow(messId, today, today.plusDays(UPCOMING_DAYS));
    }

    public List<MenuDto> forDate(Long messId, LocalDate date) {
        return forWindow(messId, date, date);
    }

    /**
     * Every meal in the window with its dishes, in two queries rather than one per meal, because
     * the editor shows a whole week at once.
     */
    private List<MenuDto> forWindow(Long messId, LocalDate from, LocalDate to) {
        List<Meal> window =
                meals.findByMessIdAndMealDateBetweenOrderByMealDateAscMealTypeAsc(messId, from, to);
        if (window.isEmpty()) {
            return List.of();
        }
        List<Menu> rows = menus.findByMealIdIn(window.stream().map(Meal::getId).toList());
        Map<Long, Menu> menuByMeal = new HashMap<>();
        for (Menu menu : rows) {
            menuByMeal.put(menu.getMeal().getId(), menu);
        }
        Map<Long, List<FoodItemOption>> itemsByMenu = new HashMap<>();
        if (!rows.isEmpty()) {
            for (MenuItem item : menuItems.findForMenus(rows.stream().map(Menu::getId).toList())) {
                itemsByMenu.computeIfAbsent(item.getMenu().getId(), key -> new ArrayList<>())
                        .add(new FoodItemOption(item.getFoodItem().getId(),
                                item.getFoodItem().getName(),
                                item.getFoodItem().getCategory().name(),
                                DEFAULT_POPULARITY));
            }
        }
        return window.stream().map(meal -> {
            Menu menu = menuByMeal.get(meal.getId());
            return new MenuDto(meal.getId(), meal.getMealDate().toString(),
                    meal.getMealType().name(),
                    menu == null ? null : menu.getNotes(),
                    menu == null ? List.of()
                            : itemsByMenu.getOrDefault(menu.getId(), List.of()));
        }).toList();
    }

    public MenuDto forMeal(Long mealId, Long messId) {
        Meal meal = requireMeal(mealId, messId);
        List<FoodItemOption> items = menus.findByMealId(mealId)
                .map(menu -> menuItems.findForMenu(menu.getId()).stream()
                        .map(item -> new FoodItemOption(item.getFoodItem().getId(),
                                item.getFoodItem().getName(),
                                item.getFoodItem().getCategory().name(), DEFAULT_POPULARITY))
                        .toList())
                .orElse(List.of());
        String notes = menus.findByMealId(mealId).map(Menu::getNotes).orElse(null);
        return new MenuDto(meal.getId(), meal.getMealDate().toString(), meal.getMealType().name(),
                notes, items);
    }

    @Transactional
    public MenuDto replace(Long mealId, Long messId, List<Long> foodItemIds, Long actorUserId) {
        Meal meal = requireMeal(mealId, messId);
        if (foodItemIds == null || foodItemIds.isEmpty()) {
            throw new BusinessRuleException("A menu needs at least one dish.");
        }
        List<FoodItem> chosen = foodItems.findAllById(foodItemIds);
        if (chosen.size() != foodItemIds.stream().distinct().count()) {
            throw new NotFoundException("One of the chosen dishes does not exist.");
        }

        Menu menu = menus.findByMealId(mealId).orElseGet(() -> {
            Menu created = new Menu();
            created.setMeal(meal);
            return created;
        });
        User actor = actorUserId == null ? null : users.findById(actorUserId).orElse(null);
        menu.setCreatedBy(actor);
        Menu savedMenu = menus.save(menu);

        // Replace rather than merge: the editor sends the complete list it wants.
        if (savedMenu.getId() != null) {
            menuItems.deleteByMenuId(savedMenu.getId());
            menuItems.flush();
        }
        List<MenuItem> rows = new ArrayList<>(chosen.size());
        for (FoodItem item : chosen) {
            MenuItem row = new MenuItem();
            row.setMenu(savedMenu);
            row.setFoodItem(item);
            rows.add(row);
        }
        menuItems.saveAll(rows);

        return new MenuDto(meal.getId(), meal.getMealDate().toString(), meal.getMealType().name(),
                savedMenu.getNotes(),
                chosen.stream()
                        .map(item -> new FoodItemOption(item.getId(), item.getName(),
                                item.getCategory().name(), DEFAULT_POPULARITY))
                        .toList());
    }

    /** What the forecast says now, against what it would say with a different menu. */
    public MenuImpactResponse impactPreview(Long mealId, Long messId, List<Long> proposedFoodItemIds) {
        Meal meal = requireMeal(mealId, messId);
        if (proposedFoodItemIds == null || proposedFoodItemIds.isEmpty()) {
            throw new BusinessRuleException("Choose the dishes you want to compare against.");
        }
        return new MenuImpactResponse(
                predictionService.simulate(meal, null, null),
                predictionService.simulate(meal, null, proposedFoodItemIds));
    }

    private Meal requireMeal(Long mealId, Long messId) {
        Meal meal = meals.findWithMess(mealId)
                .orElseThrow(() -> new NotFoundException("That meal does not exist."));
        if (messId != null && !meal.getMess().getId().equals(messId)) {
            throw new BusinessRuleException("That meal belongs to another mess.");
        }
        return meal;
    }
}
