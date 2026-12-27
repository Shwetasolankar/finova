package com.finova.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Creates and verifies short-lived JWT access tokens (HMAC signed). */
@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);

    private final SecretKey key;
    private final String issuer;
    private final long accessMinutes;
    private final Clock clock;

    public JwtService(@Value("${finova.jwt.secret:}") String secret,
                      @Value("${finova.jwt.issuer:finova}") String issuer,
                      @Value("${finova.jwt.access-token-minutes:15}") long accessMinutes,
                      Clock clock) {
        byte[] keyBytes;
        if (secret == null || secret.isBlank()) {
            keyBytes = new byte[64];
            new SecureRandom().nextBytes(keyBytes);
            log.warn("JWT_SECRET is not set: using a temporary random secret. "
                    + "Everyone is logged out when the server restarts. Set JWT_SECRET in production.");
        } else {
            keyBytes = secret.getBytes(StandardCharsets.UTF_8);
            if (keyBytes.length < 32) {
                throw new IllegalStateException("JWT_SECRET must be at least 32 characters long.");
            }
        }
        this.key = Keys.hmacShaKeyFor(keyBytes);
        this.issuer = issuer;
        this.accessMinutes = accessMinutes;
        this.clock = clock;
    }

    public String createAccessToken(Long userId, String email, Set<String> roles) {
        Instant now = clock.instant();
        return Jwts.builder()
                .issuer(issuer)
                .subject(String.valueOf(userId))
                .claim("email", email)
                .claim("roles", List.copyOf(roles))
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(Duration.ofMinutes(accessMinutes))))
                .signWith(key)
                .compact();
    }

    /** @throws io.jsonwebtoken.JwtException if the token is invalid, tampered with or expired */
    public AuthenticatedUser parse(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .requireIssuer(issuer)
                .clock(() -> Date.from(clock.instant()))
                .build()
                .parseSignedClaims(token)
                .getPayload();
        List<?> rawRoles = claims.get("roles", List.class);
        Set<String> roles = rawRoles == null ? Set.of()
                : rawRoles.stream().map(Object::toString).collect(Collectors.toSet());
        return new AuthenticatedUser(Long.valueOf(claims.getSubject()), claims.get("email", String.class), roles);
    }

    public long accessTtlSeconds() {
        return accessMinutes * 60;
    }
}
