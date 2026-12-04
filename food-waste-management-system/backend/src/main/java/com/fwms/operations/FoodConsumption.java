package com.fwms.operations;

import com.fwms.common.AuditableEntity;
import com.fwms.meal.Meal;
import com.fwms.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** What was actually served at one meal: the attendance that the prediction is scored against. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "food_consumption")
public class FoodConsumption extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meal_id", nullable = false, unique = true)
    private Meal meal;

    @Column(name = "students_served", nullable = false)
    private Integer studentsServed;

    @Column(name = "bookings_count", nullable = false)
    private Integer bookingsCount;

    @Column(name = "served_qty_kg", nullable = false, precision = 10, scale = 2)
    private BigDecimal servedQtyKg;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recorded_by")
    private User recordedBy;
}
