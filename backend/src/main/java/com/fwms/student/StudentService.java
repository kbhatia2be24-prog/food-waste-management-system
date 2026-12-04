package com.fwms.student;

import com.fwms.analytics.AnalyticsDtos.LeaderboardEntry;
import com.fwms.analytics.AnalyticsService;
import com.fwms.common.BusinessRuleException;
import com.fwms.common.ConflictException;
import com.fwms.common.NotFoundException;
import com.fwms.feedback.Feedback;
import com.fwms.feedback.FeedbackRepository;
import com.fwms.feedback.FeedbackStatus;
import com.fwms.feedback.FeedbackType;
import com.fwms.meal.Meal;
import com.fwms.meal.MealRepository;
import com.fwms.meal.MealTimes;
import com.fwms.menu.Menu;
import com.fwms.menu.MenuItem;
import com.fwms.menu.MenuItemRepository;
import com.fwms.menu.MenuRepository;
import com.fwms.operations.MealAttendance;
import com.fwms.operations.MealAttendanceRepository;
import com.fwms.student.StudentDtos.BookingHistoryEntry;
import com.fwms.student.StudentDtos.FeedbackDto;
import com.fwms.student.StudentDtos.FeedbackRequest;
import com.fwms.student.StudentDtos.FoodItemDto;
import com.fwms.student.StudentDtos.MessSummaryDto;
import com.fwms.student.StudentDtos.WeekMealDto;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Everything a student can do: see the week, book a meal, rate it or report a problem. */
@Service
@Transactional(readOnly = true)
public class StudentService {

    /** How far ahead the menu is shown, and how far back the booking history goes. */
    private static final int WEEK_AHEAD_DAYS = 7;
    private static final int HISTORY_DAYS = 30;

    private final StudentRepository students;
    private final MealRepository meals;
    private final MenuRepository menus;
    private final MenuItemRepository menuItems;
    private final MealAttendanceRepository attendance;
    private final FeedbackRepository feedback;
    private final MealTimes mealTimes;
    private final AnalyticsService analytics;

    public StudentService(StudentRepository students,
                          MealRepository meals,
                          MenuRepository menus,
                          MenuItemRepository menuItems,
                          MealAttendanceRepository attendance,
                          FeedbackRepository feedback,
                          MealTimes mealTimes,
                          AnalyticsService analytics) {
        this.students = students;
        this.meals = meals;
        this.menus = menus;
        this.menuItems = menuItems;
        this.attendance = attendance;
        this.feedback = feedback;
        this.mealTimes = mealTimes;
        this.analytics = analytics;
    }

    public Student requireStudent(Long userId) {
        return students.findByUserId(userId).orElseThrow(() -> new NotFoundException(
                "No student record is linked to your account. Ask the mess office to add one."));
    }

    /** The coming week's meals for the student's mess, with their own booking state on each. */
    public List<WeekMealDto> week(Long userId) {
        Student student = requireStudent(userId);
        LocalDate today = LocalDate.now();
        List<Meal> window = meals.findByMessIdAndMealDateBetweenOrderByMealDateAscMealTypeAsc(
                student.getMess().getId(), today, today.plusDays(WEEK_AHEAD_DAYS));
        if (window.isEmpty()) {
            return List.of();
        }

        Map<Long, List<FoodItemDto>> itemsByMeal = menuItemsFor(window);
        Map<Long, Boolean> booked = bookingsFor(student, window);
        LocalDateTime now = LocalDateTime.now();

        List<WeekMealDto> out = new ArrayList<>(window.size());
        for (Meal meal : window) {
            boolean locked = mealTimes.bookingClosed(meal, now);
            out.add(new WeekMealDto(
                    meal.getId(),
                    meal.getMealDate().toString(),
                    meal.getMealType().name(),
                    meal.getWeather() == null ? null : meal.getWeather().name(),
                    meal.getEventType() == null ? null : meal.getEventType().name(),
                    itemsByMeal.getOrDefault(meal.getId(), List.of()),
                    booked.get(meal.getId()),
                    locked,
                    locked ? mealTimes.closedReason(meal) : null));
        }
        return out;
    }

    @Transactional
    public WeekMealDto setAttendance(Long userId, Long mealId, boolean willAttend) {
        Student student = requireStudent(userId);
        Meal meal = meals.findById(mealId)
                .orElseThrow(() -> new NotFoundException("That meal does not exist."));
        if (!meal.getMess().getId().equals(student.getMess().getId())) {
            throw new BusinessRuleException("You can only book meals at your own mess.");
        }
        if (mealTimes.bookingClosed(meal, LocalDateTime.now())) {
            // 422 rather than 409: the request was well formed, a rule refused it.
            throw new BusinessRuleException(mealTimes.closedReason(meal)
                    + " Bookings close " + mealTimes.cutoffWindow().toHours()
                    + " hours before service so the kitchen can cook to the right number.");
        }

        MealAttendance row = attendance.findByMealIdAndStudentId(mealId, student.getId())
                .orElseGet(() -> {
                    MealAttendance created = new MealAttendance();
                    created.setMeal(meal);
                    created.setStudent(student);
                    return created;
                });
        row.setWillAttend(willAttend);
        row.setMarkedAt(LocalDateTime.now());
        attendance.save(row);

        Map<Long, List<FoodItemDto>> items = menuItemsFor(List.of(meal));
        return new WeekMealDto(
                meal.getId(),
                meal.getMealDate().toString(),
                meal.getMealType().name(),
                meal.getWeather() == null ? null : meal.getWeather().name(),
                meal.getEventType() == null ? null : meal.getEventType().name(),
                items.getOrDefault(meal.getId(), List.of()),
                willAttend,
                false,
                null);
    }

    @Transactional
    public FeedbackDto addFeedback(Long userId, Long mealId, FeedbackRequest request) {
        Student student = requireStudent(userId);
        Meal meal = meals.findById(mealId)
                .orElseThrow(() -> new NotFoundException("That meal does not exist."));
        if (!meal.getMess().getId().equals(student.getMess().getId())) {
            throw new BusinessRuleException("You can only give feedback on meals at your own mess.");
        }
        if (meal.getMealDate().isAfter(LocalDate.now())) {
            throw new BusinessRuleException("You can rate a meal once it has been served.");
        }

        FeedbackType type = parseType(request.type());
        if (type == FeedbackType.RATING) {
            if (request.rating() == null || request.rating() < 1 || request.rating() > 5) {
                throw new BusinessRuleException("A rating must be between 1 and 5.");
            }
            feedback.findByMealIdAndStudentIdAndType(mealId, student.getId(), FeedbackType.RATING)
                    .ifPresent(existing -> {
                        throw new ConflictException("You have already rated this meal.");
                    });
        } else if (request.comment() == null || request.comment().isBlank()) {
            throw new BusinessRuleException("Describe the problem so the mess manager can act on it.");
        }

        Feedback row = new Feedback();
        row.setMeal(meal);
        row.setStudent(student);
        row.setType(type);
        row.setRating(type == FeedbackType.RATING ? request.rating() : null);
        row.setComment(request.comment());
        // Only an issue needs following up, so only an issue carries a status.
        row.setStatus(type == FeedbackType.ISSUE ? FeedbackStatus.OPEN : null);
        return toDto(feedback.save(row));
    }

    public List<BookingHistoryEntry> history(Long userId) {
        Student student = requireStudent(userId);
        LocalDate today = LocalDate.now();
        List<Meal> window = meals.findByMessIdAndMealDateBetweenOrderByMealDateAscMealTypeAsc(
                student.getMess().getId(), today.minusDays(HISTORY_DAYS), today);
        if (window.isEmpty()) {
            return List.of();
        }
        Map<Long, Boolean> booked = bookingsFor(student, window);
        List<BookingHistoryEntry> out = new ArrayList<>(window.size());
        for (Meal meal : window) {
            out.add(new BookingHistoryEntry(meal.getId(), meal.getMealDate().toString(),
                    meal.getMealType().name(), Boolean.TRUE.equals(booked.get(meal.getId()))));
        }
        return out;
    }

    public List<FeedbackDto> myFeedback(Long userId) {
        Student student = requireStudent(userId);
        return feedback.findForStudent(student.getId()).stream().map(this::toDto).toList();
    }

    /** The student's own mess, its measured impact, and where it stands against the others. */
    public MessSummaryDto messSummary(Long userId) {
        Student student = requireStudent(userId);
        Long messId = student.getMess().getId();
        List<LeaderboardEntry> board = analytics.leaderboard();
        Integer rank = board.stream()
                .filter(entry -> entry.messId().equals(messId))
                .map(LeaderboardEntry::rank)
                .findFirst()
                .orElse(null);
        return new MessSummaryDto(
                student.getMess().getName(),
                analytics.impact(List.of(messId)),
                rank,
                board.isEmpty() ? null : board.size());
    }

    // ---- Helpers ----

    private Map<Long, List<FoodItemDto>> menuItemsFor(List<Meal> window) {
        List<Long> mealIds = window.stream().map(Meal::getId).toList();
        List<Menu> found = menus.findByMealIdIn(mealIds);
        if (found.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> mealByMenu = new HashMap<>();
        for (Menu menu : found) {
            mealByMenu.put(menu.getId(), menu.getMeal().getId());
        }
        Map<Long, List<FoodItemDto>> byMeal = new HashMap<>();
        for (MenuItem item : menuItems.findForMenus(mealByMenu.keySet())) {
            Long mealId = mealByMenu.get(item.getMenu().getId());
            // Popularity is not scored per dish yet, so a neutral value is sent rather than a guess.
            byMeal.computeIfAbsent(mealId, key -> new ArrayList<>())
                    .add(new FoodItemDto(item.getFoodItem().getId(), item.getFoodItem().getName(), 0.6));
        }
        return byMeal;
    }

    private Map<Long, Boolean> bookingsFor(Student student, List<Meal> window) {
        List<Long> mealIds = window.stream().map(Meal::getId).toList();
        Map<Long, Boolean> booked = new HashMap<>();
        for (MealAttendance row : attendance.findByStudentIdAndMealIdIn(student.getId(), mealIds)) {
            booked.put(row.getMeal().getId(), row.isWillAttend());
        }
        return booked;
    }

    private FeedbackDto toDto(Feedback row) {
        return new FeedbackDto(
                row.getId(),
                row.getMeal().getId(),
                row.getMeal().getMealDate().toString(),
                row.getMeal().getMealType().name(),
                row.getType().name(),
                row.getRating(),
                row.getComment(),
                row.getStatus() == FeedbackStatus.RESOLVED);
    }

    private static FeedbackType parseType(String value) {
        if (value == null || value.isBlank()) {
            return FeedbackType.RATING;
        }
        try {
            return FeedbackType.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleException("Feedback type must be RATING or ISSUE.");
        }
    }

    public Optional<Student> findByUserId(Long userId) {
        return students.findByUserId(userId);
    }
}
