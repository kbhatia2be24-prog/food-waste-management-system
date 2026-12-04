package com.fwms.auth;

import com.fwms.user.Role;

/**
 * The principal held in the security context for the duration of one request. It carries the mess
 * the user belongs to so that the service layer can scope queries without re-reading the user.
 */
public record AuthenticatedUser(
        Long id,
        String email,
        Role role,
        Long messId) {
}
