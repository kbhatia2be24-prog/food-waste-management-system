package com.fwms.common;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * Shared created_at / updated_at columns. Every table in V1__create_core_tables.sql carries both,
 * so every entity extends this class.
 */
@Getter
@Setter
@MappedSuperclass
public abstract class AuditableEntity {

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void applyInsertTimestamps() {
        LocalDateTime now = LocalDateTime.now();
        // The seeder supplies its own created_at for historical rows, so an existing value is kept.
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
    }

    @PreUpdate
    void applyUpdateTimestamp() {
        updatedAt = LocalDateTime.now();
    }
}
