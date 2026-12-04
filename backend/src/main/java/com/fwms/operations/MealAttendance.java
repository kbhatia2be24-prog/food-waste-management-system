package com.fwms.operations;

import com.fwms.common.AuditableEntity;
import com.fwms.meal.Meal;
import com.fwms.student.Student;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A student's booking for one meal: the signal the model uses in place of guesswork. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "meal_attendance")
public class MealAttendance extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meal_id", nullable = false)
    private Meal meal;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @Column(name = "will_attend", nullable = false)
    private boolean willAttend;

    @Column(name = "marked_at", nullable = false)
    private LocalDateTime markedAt;
}
