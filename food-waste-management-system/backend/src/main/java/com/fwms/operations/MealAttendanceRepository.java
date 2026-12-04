package com.fwms.operations;

import com.fwms.operations.MealAggregates.BookingsByMeal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MealAttendanceRepository extends JpaRepository<MealAttendance, Long> {

    Optional<MealAttendance> findByMealIdAndStudentId(Long mealId, Long studentId);

    List<MealAttendance> findByStudentIdAndMealIdIn(Long studentId, Collection<Long> mealIds);

    long countByMealIdAndWillAttendTrue(Long mealId);

    @Query("""
            select new com.fwms.operations.MealAggregates$BookingsByMeal(a.meal.id, count(a))
            from MealAttendance a
            where a.meal.id in :mealIds and a.willAttend = true
            group by a.meal.id
            """)
    List<BookingsByMeal> countBookings(@Param("mealIds") Collection<Long> mealIds);
}
