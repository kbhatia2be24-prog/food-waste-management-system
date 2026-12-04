package com.fwms.auth;

import java.time.Instant;

/** The body of a successful login: the bearer token, when it expires, and who signed in. */
public record LoginResponse(
        String token,
        Instant expiresAt,
        UserProfile user) {
}
