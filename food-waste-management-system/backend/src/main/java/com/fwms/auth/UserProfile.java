package com.fwms.auth;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fwms.user.Role;

/**
 * The signed in user as the frontend consumes it. The mess fields describe the manager's own mess
 * or the student's mess, and are null for an admin, who is not scoped to one.
 */
public record UserProfile(
        Long id,
        String fullName,
        String email,
        Role role,
        Long messId,
        String messName,
        String messLocation,
        @JsonInclude(JsonInclude.Include.ALWAYS) StudentProfile student) {
}
