package com.fwms.meal;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * When each meal is served, and therefore when its booking closes. Bookings shut a fixed number of
 * hours before service so the kitchen has a firm number to cook to; that cutoff is the whole point
 * of collecting attendance in advance.
 */
@Component
public class MealTimes {

    private final LocalTime breakfast;
    private final LocalTime lunch;
    private final LocalTime dinner;
    private final Duration cutoff;

    public MealTimes(@Value("${fwms.meal-start.breakfast}") String breakfast,
                     @Value("${fwms.meal-start.lunch}") String lunch,
                     @Value("${fwms.meal-start.dinner}") String dinner,
                     @Value("${fwms.booking-cutoff-hours}") long cutoffHours) {
        this.breakfast = LocalTime.parse(breakfast);
        this.lunch = LocalTime.parse(lunch);
        this.dinner = LocalTime.parse(dinner);
        this.cutoff = Duration.ofHours(cutoffHours);
    }

    public LocalTime startOf(MealType mealType) {
        return switch (mealType) {
            case BREAKFAST -> breakfast;
            case LUNCH -> lunch;
            case DINNER -> dinner;
        };
    }

    public LocalDateTime serviceAt(LocalDate date, MealType mealType) {
        return LocalDateTime.of(date, startOf(mealType));
    }

    public LocalDateTime cutoffAt(LocalDate date, MealType mealType) {
        return serviceAt(date, mealType).minus(cutoff);
    }

    /** A meal's booking window is shut once the cutoff has passed. */
    public boolean bookingClosed(Meal meal, LocalDateTime now) {
        LocalDateTime cutoffAt = meal.getBookingCutoffAt() != null
                ? meal.getBookingCutoffAt()
                : cutoffAt(meal.getMealDate(), meal.getMealType());
        return now.isAfter(cutoffAt);
    }

    public String closedReason(Meal meal) {
        LocalDateTime cutoffAt = meal.getBookingCutoffAt() != null
                ? meal.getBookingCutoffAt()
                : cutoffAt(meal.getMealDate(), meal.getMealType());
        return "Booking closed at " + cutoffAt.toLocalTime() + " on " + cutoffAt.toLocalDate() + ".";
    }

    public Duration cutoffWindow() {
        return cutoff;
    }
}
