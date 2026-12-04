package com.fwms.feedback;

import com.fwms.operations.MealAggregates.RatingByDish;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FeedbackRepository extends JpaRepository<Feedback, Long> {

    List<Feedback> findByMealId(Long mealId);

    Optional<Feedback> findByMealIdAndStudentIdAndType(Long mealId, Long studentId, FeedbackType type);

    @Query("""
            select f from Feedback f
            join fetch f.meal m
            where f.student.id = :studentId
            order by m.mealDate desc, f.id desc
            """)
    List<Feedback> findForStudent(@Param("studentId") Long studentId);

    /** Open issues for a mess, so a manager sees what still needs action. */
    @Query("""
            select f from Feedback f
            join fetch f.meal m
            join fetch f.student s
            where m.mess.id = :messId and f.type = com.fwms.feedback.FeedbackType.ISSUE
            order by case when f.status = com.fwms.feedback.FeedbackStatus.OPEN then 0 else 1 end,
                     m.mealDate desc, f.id desc
            """)
    List<Feedback> findIssuesForMess(@Param("messId") Long messId);

    @Query("""
            select new com.fwms.operations.MealAggregates$RatingByDish(
                   f.foodItem.id, f.foodItem.name, avg(f.rating), count(f))
            from Feedback f
            where f.meal.id in :mealIds
              and f.type = com.fwms.feedback.FeedbackType.RATING
              and f.foodItem is not null
              and f.rating is not null
            group by f.foodItem.id, f.foodItem.name
            """)
    List<RatingByDish> averageRatingByDish(@Param("mealIds") Collection<Long> mealIds);

    /** Every rated dish's mean score, for the dish catalogue's popularity column. */
    @Query("""
            select new com.fwms.operations.MealAggregates$RatingByDish(
                   f.foodItem.id, f.foodItem.name, avg(f.rating), count(f))
            from Feedback f
            where f.type = com.fwms.feedback.FeedbackType.RATING
              and f.foodItem is not null
              and f.rating is not null
            group by f.foodItem.id, f.foodItem.name
            """)
    List<RatingByDish> averageRatingPerDish();

    @Query("""
            select avg(f.rating) from Feedback f
            where f.meal.id in :mealIds
              and f.type = com.fwms.feedback.FeedbackType.RATING
              and f.rating is not null
            """)
    Double averageRating(@Param("mealIds") Collection<Long> mealIds);
}
