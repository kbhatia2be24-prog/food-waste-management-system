package com.fwms.audit;

/** One line of the audit log, in the order the admin table shows it. */
public final class AuditDtos {

    private AuditDtos() {
    }

    public record AuditEntryDto(
            Long id,
            String timestamp,
            String userName,
            String role,
            String action,
            String entity,
            String entityId,
            String details) {
    }
}
