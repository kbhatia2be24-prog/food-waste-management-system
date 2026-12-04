package com.fwms.auth;

import com.fwms.user.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Issues and verifies the bearer tokens the frontend stores. The token carries the user id as its
 * subject and the role as a claim; everything else is read from the database on each request, so a
 * deactivated account stops working before its token expires.
 */
@Service
public class JwtService {

    /** HS256 needs a key of at least this many bytes, and the shared secret is the key. */
    private static final int MINIMUM_SECRET_LENGTH = 32;
    private static final String ROLE_CLAIM = "role";

    private final SecretKey key;
    private final Duration expiry;

    public JwtService(@Value("${fwms.jwt.secret:}") String secret,
                      @Value("${fwms.jwt.expiry-minutes:480}") long expiryMinutes) {
        String trimmed = secret == null ? "" : secret.strip();
        if (trimmed.length() < MINIMUM_SECRET_LENGTH) {
            throw new IllegalStateException("JWT_SECRET must be set to at least " + MINIMUM_SECRET_LENGTH
                    + " characters. Copy .env.example to .env at the repository root and set a random value.");
        }
        if (expiryMinutes <= 0) {
            throw new IllegalStateException("JWT_EXPIRY_MINUTES must be greater than zero.");
        }
        this.key = Keys.hmacShaKeyFor(trimmed.getBytes(StandardCharsets.UTF_8));
        this.expiry = Duration.ofMinutes(expiryMinutes);
    }

    public Instant expiryFrom(Instant issuedAt) {
        return issuedAt.plus(expiry);
    }

    public String issue(Long userId, Role role, Instant issuedAt) {
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim(ROLE_CLAIM, role.name())
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiryFrom(issuedAt)))
                .signWith(key)
                .compact();
    }

    /**
     * @return the user id the token was issued for, or null when the token is malformed, tampered
     *         with or expired. The caller turns that into a 401.
     */
    public Long userIdFrom(String token) {
        try {
            Jws<Claims> parsed = Jwts.parser().verifyWith(key).build().parseSignedClaims(token);
            return Long.valueOf(parsed.getPayload().getSubject());
        } catch (JwtException | IllegalArgumentException exception) {
            return null;
        }
    }
}
