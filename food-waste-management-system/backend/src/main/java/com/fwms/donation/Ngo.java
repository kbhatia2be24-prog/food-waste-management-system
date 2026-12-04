package com.fwms.donation;

import com.fwms.common.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A charity that collects surplus food. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "ngos")
public class Ngo extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "name", nullable = false, length = 160)
    private String name;

    @Column(name = "contact_person", nullable = false, length = 120)
    private String contactPerson;

    @Column(name = "phone", nullable = false, length = 30)
    private String phone;

    @Column(name = "email", nullable = false, length = 160)
    private String email;

    @Column(name = "city", nullable = false, length = 80)
    private String city;

    @Column(name = "active", nullable = false)
    private boolean active = true;
}
