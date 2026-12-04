package com.fwms.jobs;

import com.fwms.donation.DonationService;
import com.fwms.inventory.InventoryDtos.ForecastItem;
import com.fwms.inventory.InventoryService;
import com.fwms.meal.Meal;
import com.fwms.meal.MealRepository;
import com.fwms.meal.MealTimes;
import com.fwms.meal.MealType;
import com.fwms.mess.Mess;
import com.fwms.mess.MessRepository;
import com.fwms.notification.NotificationService;
import com.fwms.prediction.PredictionRepository;
import com.fwms.prediction.PredictionService;
import com.fwms.user.Role;
import com.fwms.user.User;
import com.fwms.user.UserRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The four jobs the system runs on its own. Each one is also safe to run twice: meals are only
 * created where none exists, predictions are only requested where none has been made for that meal
 * today, donations only expire once, and a low-stock warning is only sent while the stock is low.
 *
 * <p>Each job catches its own failures. A job that throws is not retried by the scheduler, and one
 * mess's bad data should not stop the others being processed.
 */
@Component
public class ScheduledJobs {

    private static final Logger LOG = LoggerFactory.getLogger(ScheduledJobs.class);

    /** Students book a week ahead, so meals must exist that far out. */
    private static final int MEAL_HORIZON_DAYS = 14;

    private final MessRepository messes;
    private final MealRepository meals;
    private final MealTimes mealTimes;
    private final PredictionService predictionService;
    private final PredictionRepository predictions;
    private final DonationService donationService;
    private final InventoryService inventoryService;
    private final NotificationService notifications;
    private final UserRepository users;
    private final boolean enabled;

    public ScheduledJobs(MessRepository messes,
                         MealRepository meals,
                         MealTimes mealTimes,
                         PredictionService predictionService,
                         PredictionRepository predictions,
                         DonationService donationService,
                         InventoryService inventoryService,
                         NotificationService notifications,
                         UserRepository users,
                         @Value("${fwms.jobs.enabled:true}") boolean enabled) {
        this.messes = messes;
        this.meals = meals;
        this.mealTimes = mealTimes;
        this.predictionService = predictionService;
        this.predictions = predictions;
        this.donationService = donationService;
        this.inventoryService = inventoryService;
        this.notifications = notifications;
        this.users = users;
        this.enabled = enabled;
    }

    /**
     * Creates the meals for the days ahead. Without this a student opening the booking page at the
     * end of the week would find nothing to book.
     */
    @Scheduled(cron = "${fwms.jobs.ensure-meals-cron}")
    @Transactional
    public void ensureMeals() {
        if (!enabled) {
            return;
        }
        int created = 0;
        for (Mess mess : messes.findByActiveTrueOrderByNameAsc()) {
            try {
                created += ensureMealsFor(mess);
            } catch (RuntimeException exception) {
                LOG.warn("Could not create the coming meals for mess {}", mess.getId(), exception);
            }
        }
        if (created > 0) {
            LOG.info("Created {} meals for the next {} days", created, MEAL_HORIZON_DAYS);
        }
    }

    private int ensureMealsFor(Mess mess) {
        LocalDate today = LocalDate.now();
        List<Meal> existing = meals.findByMessIdAndMealDateBetweenOrderByMealDateAscMealTypeAsc(
                mess.getId(), today, today.plusDays(MEAL_HORIZON_DAYS - 1L));
        List<Meal> toCreate = new ArrayList<>();
        for (int offset = 0; offset < MEAL_HORIZON_DAYS; offset++) {
            LocalDate date = today.plusDays(offset);
            for (MealType mealType : MealType.values()) {
                boolean alreadyThere = existing.stream()
                        .anyMatch(meal -> meal.getMealDate().equals(date)
                                && meal.getMealType() == mealType);
                if (alreadyThere) {
                    continue;
                }
                Meal meal = new Meal();
                meal.setMess(mess);
                meal.setMealDate(date);
                meal.setMealType(mealType);
                // Weather is left unset: it is recorded on the day, and the forecast treats an
                // unknown sky as average rather than guessing one.
                meal.setRegisteredStudents(mess.getRegisteredStudents());
                meal.setBookingCutoffAt(mealTimes.cutoffAt(date, mealType));
                toCreate.add(meal);
            }
        }
        meals.saveAll(toCreate);
        return toCreate.size();
    }

    /**
     * Forecasts tomorrow's meals the evening before, so a manager opening the dashboard in the
     * morning already has figures to work from instead of having to ask for them.
     */
    @Scheduled(cron = "${fwms.jobs.batch-predictions-cron}")
    @Transactional
    public void batchPredictions() {
        if (!enabled) {
            return;
        }
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        int made = 0;
        for (Meal meal : meals.findByMealDateOrderByMessIdAscMealTypeAsc(tomorrow)) {
            try {
                // Skip a meal a manager has already asked about, so the overnight run never
                // overwrites the figures they were working from.
                if (predictions.findFirstByMealIdOrderByCreatedAtDescIdDesc(meal.getId()).isPresent()) {
                    continue;
                }
                predictionService.predictAndStore(meal, null);
                made++;
            } catch (RuntimeException exception) {
                LOG.warn("Could not forecast meal {}", meal.getId(), exception);
            }
        }
        if (made > 0) {
            LOG.info("Forecast {} meals for {}", made, tomorrow);
        }
    }

    /** Closes offers nobody collected, so the donations board shows only live ones. */
    @Scheduled(cron = "${fwms.jobs.expire-donations-cron}")
    public void expireDonations() {
        if (!enabled) {
            return;
        }
        try {
            int expired = donationService.expireStale();
            if (expired > 0) {
                LOG.info("Expired {} donation offers that passed their collection window", expired);
            }
        } catch (RuntimeException exception) {
            LOG.warn("Could not expire the stale donation offers", exception);
        }
    }

    /** Tells each manager which ingredients have fallen below their reorder level. */
    @Scheduled(cron = "${fwms.jobs.low-stock-cron}")
    @Transactional
    public void lowStockWarnings() {
        if (!enabled) {
            return;
        }
        for (User manager : users.findAll()) {
            if (manager.getRole() != Role.MESS_MANAGER || !manager.isActive()
                    || manager.getMess() == null) {
                continue;
            }
            try {
                List<ForecastItem> low = inventoryService.forecast(manager.getMess().getId()).stream()
                        .filter(ForecastItem::belowReorderLevel)
                        .toList();
                if (low.isEmpty()) {
                    continue;
                }
                String names = low.stream().map(ForecastItem::ingredient).limit(5)
                        .reduce((left, right) -> left + ", " + right).orElse("");
                String body = low.size() <= 5
                        ? names + " are below their reorder level."
                        : names + " and " + (low.size() - 5) + " more are below their reorder level.";
                notifications.notifyUser(manager, "Stock running low", body, "Inventory", null);
            } catch (RuntimeException exception) {
                LOG.warn("Could not check stock for mess {}", manager.getMess().getId(), exception);
            }
        }
    }
}
