package com.finova.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.finova.auth.dto.ClientInfo;
import com.finova.auth.entity.RefreshToken;
import com.finova.auth.repository.RefreshTokenRepository;
import com.finova.auth.service.RefreshTokenService;
import com.finova.auth.service.TokenUtil;
import com.finova.exception.AuthenticationFailedException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RefreshTokenServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
    private static final ClientInfo CLIENT = new ClientInfo("127.0.0.1", "test");

    private RefreshTokenRepository repo;
    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        repo = mock(RefreshTokenRepository.class);
        service = new RefreshTokenService(repo, Clock.fixed(NOW, ZoneOffset.UTC), 7);
    }

    private RefreshToken stored(String raw, Instant expires) {
        return new RefreshToken(5L, TokenUtil.sha256(raw), "family-1", expires, "ua", "ip");
    }

    @Test
    void rotationRevokesOldTokenAndIssuesNewOneInSameFamily() {
        RefreshToken old = stored("old-token", NOW.plusSeconds(3600));
        when(repo.findByTokenHash(TokenUtil.sha256("old-token"))).thenReturn(Optional.of(old));

        RefreshTokenService.Rotation result = service.rotate("old-token", CLIENT);

        assertEquals(5L, result.userId());
        assertNotEquals("old-token", result.newRawToken());
        assertEquals(NOW, old.getRevokedAt());
        verify(repo).save(old);
    }

    @Test
    void reusedTokenRevokesWholeFamilyAndFails() {
        RefreshToken used = stored("used-token", NOW.plusSeconds(3600));
        used.setRevokedAt(NOW.minusSeconds(60));
        when(repo.findByTokenHash(TokenUtil.sha256("used-token"))).thenReturn(Optional.of(used));

        assertThrows(AuthenticationFailedException.class, () -> service.rotate("used-token", CLIENT));
        verify(repo).revokeFamily("family-1", NOW);
    }

    @Test
    void expiredTokenIsRejected() {
        RefreshToken expired = stored("expired-token", NOW.minusSeconds(1));
        when(repo.findByTokenHash(TokenUtil.sha256("expired-token"))).thenReturn(Optional.of(expired));

        assertThrows(AuthenticationFailedException.class, () -> service.rotate("expired-token", CLIENT));
        verify(repo, never()).save(any());
    }

    @Test
    void unknownTokenIsRejected() {
        when(repo.findByTokenHash(any())).thenReturn(Optional.empty());
        assertThrows(AuthenticationFailedException.class, () -> service.rotate("nope", CLIENT));
    }

    @Test
    void storedValueIsHashNotRawToken() {
        String raw = service.issue(5L, "family-1", CLIENT);
        verify(repo).save(org.mockito.ArgumentMatchers.argThat(t ->
                t.getTokenHash().equals(TokenUtil.sha256(raw)) && !t.getTokenHash().equals(raw)));
        assertEquals(64, TokenUtil.sha256(raw).length());
    }

    @Test
    void logoutRevokesTheFamily() {
        RefreshToken t = stored("tok", NOW.plusSeconds(3600));
        when(repo.findByTokenHash(TokenUtil.sha256("tok"))).thenReturn(Optional.of(t));
        service.revoke("tok");
        verify(repo).revokeFamily(eq("family-1"), eq(NOW));
    }
}
