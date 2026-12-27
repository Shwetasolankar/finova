package com.finova.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.jsonwebtoken.JwtException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-123";
    private final Instant start = Instant.parse("2026-01-01T10:00:00Z");

    private JwtService serviceAt(Instant time, String secret) {
        return new JwtService(secret, "finova", 15, Clock.fixed(time, ZoneOffset.UTC));
    }

    @Test
    void tokenRoundTripKeepsUserIdEmailAndRoles() {
        JwtService jwt = serviceAt(start, SECRET);
        String token = jwt.createAccessToken(42L, "a@x.com", Set.of("USER"));
        AuthenticatedUser user = jwt.parse(token);
        assertEquals(42L, user.id());
        assertEquals("a@x.com", user.email());
        assertEquals(Set.of("USER"), user.roles());
    }

    @Test
    void expiredTokenIsRejected() {
        String token = serviceAt(start, SECRET).createAccessToken(1L, "a@x.com", Set.of("USER"));
        JwtService later = serviceAt(start.plus(Duration.ofMinutes(16)), SECRET);
        assertThrows(JwtException.class, () -> later.parse(token));
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        String token = serviceAt(start, "another-secret-another-secret-another-1").createAccessToken(1L, "a@x.com", Set.of("USER"));
        assertThrows(JwtException.class, () -> serviceAt(start, SECRET).parse(token));
    }

    @Test
    void tamperedTokenIsRejected() {
        JwtService jwt = serviceAt(start, SECRET);
        String token = jwt.createAccessToken(1L, "a@x.com", Set.of("USER"));
        String tampered = token.substring(0, token.length() - 3) + (token.endsWith("AAA") ? "BBB" : "AAA");
        assertThrows(JwtException.class, () -> jwt.parse(tampered));
    }

    @Test
    void shortSecretIsRefused() {
        assertThrows(IllegalStateException.class, () -> serviceAt(start, "too-short"));
    }

    @Test
    void blankSecretFallsBackToTemporaryRandomSecret() {
        JwtService jwt = serviceAt(start, "");
        assertEquals(1L, jwt.parse(jwt.createAccessToken(1L, "a@x.com", Set.of())).id());
        assertTrue(jwt.accessTtlSeconds() == 900);
    }
}
