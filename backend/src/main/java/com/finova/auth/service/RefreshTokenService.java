package com.finova.auth.service;

import com.finova.auth.dto.ClientInfo;
import com.finova.auth.entity.RefreshToken;
import com.finova.auth.repository.RefreshTokenRepository;
import com.finova.exception.AuthenticationFailedException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Refresh token rotation. Every refresh token can be used ONCE: using it returns a new token and revokes
 * the old one. If an already-used token shows up again (possible theft), the whole chain is revoked.
 */
@Service
public class RefreshTokenService {

    /** Result of a successful rotation. */
    public record Rotation(Long userId, String newRawToken) {}

    private final RefreshTokenRepository repository;
    private final Clock clock;
    private final long refreshDays;

    public RefreshTokenService(RefreshTokenRepository repository, Clock clock,
                               @Value("${finova.jwt.refresh-token-days:7}") long refreshDays) {
        this.repository = repository;
        this.clock = clock;
        this.refreshDays = refreshDays;
    }

    /** Creates a new refresh token and returns the raw value (shown to the client once, never stored). */
    @Transactional
    public String issue(Long userId, String familyId, ClientInfo client) {
        String raw = TokenUtil.newToken();
        Instant expires = clock.instant().plus(Duration.ofDays(refreshDays));
        repository.save(new RefreshToken(userId, TokenUtil.sha256(raw), familyId, expires,
                client.userAgent(), client.ipAddress()));
        return raw;
    }

    // noRollbackFor: the "revoke the whole family" update must be saved even though we throw afterwards.
    @Transactional(noRollbackFor = AuthenticationFailedException.class)
    public Rotation rotate(String rawToken, ClientInfo client) {
        RefreshToken token = repository.findByTokenHash(TokenUtil.sha256(rawToken))
                .orElseThrow(() -> new AuthenticationFailedException("Invalid refresh token. Please log in again."));
        Instant now = clock.instant();
        if (token.getRevokedAt() != null) {
            repository.revokeFamily(token.getFamilyId(), now);
            throw new AuthenticationFailedException("This session is no longer valid. Please log in again.");
        }
        if (token.getExpiresAt().isBefore(now)) {
            throw new AuthenticationFailedException("Your session has expired. Please log in again.");
        }
        token.setRevokedAt(now);
        repository.save(token);
        String next = issue(token.getUserId(), token.getFamilyId(), client);
        return new Rotation(token.getUserId(), next);
    }

    /** Logout: ends the whole login chain. Unknown tokens are ignored (logout is idempotent). */
    @Transactional
    public void revoke(String rawToken) {
        repository.findByTokenHash(TokenUtil.sha256(rawToken))
                .ifPresent(t -> repository.revokeFamily(t.getFamilyId(), clock.instant()));
    }

    @Transactional
    public void revokeAllForUser(Long userId) {
        repository.revokeAllForUser(userId, clock.instant());
    }
}
