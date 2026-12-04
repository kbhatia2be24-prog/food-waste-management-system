package com.fwms.student;

import com.fwms.analytics.AnalyticsDtos.ImpactDto;
import java.util.List;

/** What a student sees: the week's menu, their bookings, their feedback and their mess's impact. */
public final class StudentDtos {

    private StudentDtos() {
    }

    public record FoodItemDto(Long id, String name, double popularity) {
    }

    public record WeekMealDto(
            Long mealId,
            String mealDate,
            String mealType,
            String weather,
            String eventType,
            List<FoodItemDto> items,
            Boolean willAttend,
            boolean attendanceLocked,
            String lockReason) {
    }

    public record AttendanceRequest(boolean willAttend) {
    }

    public record FeedbackRequest(String type, Integer rating, String comment) {
    }

    public record FeedbackDto(
            Long id,
            Long mealId,
            String mealDate,
            String mealType,
            String type,
            Integer rating,
            String comment,
            boolean resolved) {
    }

    public record BookingHistoryEntry(
            Long mealId,
            String mealDate,
            String mealType,
            boolean booked) {
    }

    public record MessSummaryDto(
            String messName,
            ImpactDto impact,
            Integer leaderboardRank,
            Integer totalMesses) {
    }
}
