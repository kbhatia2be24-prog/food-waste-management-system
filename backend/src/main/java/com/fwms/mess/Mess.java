package com.fwms.mess;

import com.fwms.common.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "mess")
public class Mess extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "location", nullable = false, length = 180)
    private String location;

    @Column(name = "cost_per_kg", nullable = false, precision = 10, scale = 2)
    private BigDecimal costPerKg;

    /** The live roll strength. Each meal keeps its own snapshot of this when it is created. */
    @Column(name = "registered_students", nullable = false)
    private int registeredStudents;

    @Column(name = "active", nullable = false)
    private boolean active = true;
}
