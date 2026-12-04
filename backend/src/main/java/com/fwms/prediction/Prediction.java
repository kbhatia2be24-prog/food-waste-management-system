package com.fwms.prediction;

import com.fwms.common.AuditableEntity;
import com.fwms.meal.Meal;
import com.fwms.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * One stored forecast for a meal. Predictions are kept rather than recomputed so that the
 * predicted-versus-actual comparison has history, and so a meal can be re-forecast as bookings
 * arrive without losing the earlier answer.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "predictions")
public class Prediction extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meal_id", nullable = false)
    private Meal meal;

    @Column(name = "predicted_attendance", nullable = false)
    private Integer predictedAttendance;

    @Column(name = "recommended_qty_kg", nullable = false, precision = 10, scale = 2)
    private BigDecimal recommendedQtyKg;

    @Column(name = "expected_waste_kg", nullable = false, precision = 10, scale = 2)
    private BigDecimal expectedWasteKg;

    /** What would have been cooked without the model, used to express the reduction. */
    @Column(name = "baseline_qty_kg", nullable = false, precision = 10, scale = 2)
    private BigDecimal baselineQtyKg;

    @Column(name = "reduction_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal reductionPercent;

    @Enumerated(EnumType.STRING)
    @Column(name = "waste_risk", nullable = false, length = 20)
    private Risk wasteRisk = Risk.UNKNOWN;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20)
    private PredictionSource source = PredictionSource.FALLBACK;

    @Column(name = "model_version", length = 60)
    private String modelVersion;

    /** The request sent to the model, as JSON, so a past prediction can be explained. */
    @Column(name = "input_payload", length = 4000)
    private String inputPayload;

    /** The per-factor contributions the model returned, as JSON. */
    @Column(name = "top_factors", length = 4000)
    private String topFactors;

    @Column(name = "message", length = 500)
    private String message;

    @Column(name = "range_low")
    private Integer rangeLow;

    @Column(name = "range_high")
    private Integer rangeHigh;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requested_by")
    private User requestedBy;
}
