package com.fwms.audit;

import com.fwms.audit.AuditDtos.AuditEntryDto;
import com.fwms.user.User;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes the audit trail. Recording an action must never be the reason an action fails, so every
 * write runs in its own transaction and swallows its own errors: a full audit table or a renamed
 * column should not stop a manager saving the day's figures.
 */
@Service
public class AuditService {

    private static final Logger LOG = LoggerFactory.getLogger(AuditService.class);

    /** The detail column holds 1000 characters. */
    private static final int MAX_DETAIL = 1000;

    private final AuditLogRepository entries;

    public AuditService(AuditLogRepository entries) {
        this.entries = entries;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(User actor, String action, String entityType, Object entityId, String detail) {
        try {
            AuditLog row = new AuditLog();
            row.setActorUser(actor);
            row.setAction(action);
            row.setEntityType(entityType);
            row.setEntityId(entityId == null ? null : String.valueOf(entityId));
            row.setDetail(detail == null || detail.length() <= MAX_DETAIL
                    ? detail : detail.substring(0, MAX_DETAIL));
            entries.save(row);
        } catch (RuntimeException exception) {
            LOG.warn("Could not write the audit entry for {} on {}", action, entityType, exception);
        }
    }

    @Transactional(readOnly = true)
    public List<AuditEntryDto> recent(String action, String entity, String role, int limit) {
        return entries.findRecent(PageRequest.of(0, Math.min(Math.max(limit, 1), 1000))).stream()
                // Filtering in memory keeps one indexed query serving every combination of the
                // three optional filters; the page asks for at most a thousand rows.
                .filter(row -> matches(row.getAction(), action))
                .filter(row -> matches(row.getEntityType(), entity))
                .filter(row -> role == null || role.isBlank()
                        || (row.getActorUser() != null
                                && row.getActorUser().getRole().name().equalsIgnoreCase(role)))
                .map(AuditService::toDto)
                .toList();
    }

    private static boolean matches(String value, String filter) {
        if (filter == null || filter.isBlank()) {
            return true;
        }
        return value != null && value.toLowerCase().contains(filter.trim().toLowerCase());
    }

    private static AuditEntryDto toDto(AuditLog row) {
        User actor = row.getActorUser();
        return new AuditEntryDto(
                row.getId(),
                row.getCreatedAt() == null ? null : row.getCreatedAt().toString(),
                actor == null ? "System" : actor.getFullName(),
                actor == null ? null : actor.getRole().name(),
                row.getAction(),
                row.getEntityType(),
                row.getEntityId(),
                row.getDetail());
    }
}
