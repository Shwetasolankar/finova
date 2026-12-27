package com.finova.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.finova.auth.dto.AuthResponse;
import com.finova.auth.dto.ClientInfo;
import com.finova.auth.dto.LoginRequest;
import com.finova.auth.dto.RegisterRequest;
import com.finova.auth.entity.LoginActivity;
import com.finova.auth.repository.EmailVerificationTokenRepository;
import com.finova.auth.repository.LoginActivityRepository;
import com.finova.auth.repository.PasswordResetTokenRepository;
import com.finova.auth.service.AuthService;
import com.finova.auth.service.EmailSender;
import com.finova.auth.service.RefreshTokenService;
import com.finova.exception.AccountDisabledException;
import com.finova.exception.AuthenticationFailedException;
import com.finova.exception.BusinessRuleException;
import com.finova.exception.ConflictException;
import com.finova.security.JwtService;
import com.finova.user.dto.UserResponse;
import com.finova.user.entity.Role;
import com.finova.user.entity.User;
import com.finova.user.entity.UserStatus;
import com.finova.user.repository.RoleRepository;
import com.finova.user.repository.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthServiceTest {

    private static final ClientInfo CLIENT = new ClientInfo("127.0.0.1", "test");

    private UserRepository users;
    private RoleRepository roles;
    private RefreshTokenService refreshTokens;
    private PasswordResetTokenRepository resetTokens;
    private EmailVerificationTokenRepository verifyTokens;
    private LoginActivityRepository activity;
    private EmailSender email;
    private PasswordEncoder encoder;
    private AuthService service;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        roles = mock(RoleRepository.class);
        refreshTokens = mock(RefreshTokenService.class);
        resetTokens = mock(PasswordResetTokenRepository.class);
        verifyTokens = mock(EmailVerificationTokenRepository.class);
        activity = mock(LoginActivityRepository.class);
        email = mock(EmailSender.class);
        encoder = new BCryptPasswordEncoder(4); // low cost = fast tests
        Clock clock = Clock.fixed(Instant.parse("2026-01-01T10:00:00Z"), ZoneOffset.UTC);
        JwtService jwt = new JwtService("test-secret-test-secret-test-secret-123", "finova", 15, clock);

        when(roles.findByName("USER")).thenReturn(Optional.of(new Role("USER")));
        when(users.saveAndFlush(any(User.class))).thenAnswer(i -> i.getArgument(0));
        when(refreshTokens.issue(any(), anyString(), any())).thenReturn("raw-refresh-token");

        service = new AuthService(users, roles, encoder, jwt, refreshTokens, resetTokens, verifyTokens, activity,
                email, clock, "http://localhost:5173", false, 30, 24);
    }

    private User existingUser(String rawPassword, UserStatus status) {
        User u = new User();
        u.setEmail("asha@example.com");
        u.setFullName("Asha");
        u.setPasswordHash(encoder.encode(rawPassword));
        u.setStatus(status);
        u.getRoles().add(new Role("USER"));
        when(users.findByEmail("asha@example.com")).thenReturn(Optional.of(u));
        return u;
    }

    // ---------------- register

    @Test
    void registerStoresBcryptHashNotThePlainPassword() {
        service.register(new RegisterRequest("Asha", "  Asha@Example.com ", "Secret123", null));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).saveAndFlush(saved.capture());
        User user = saved.getValue();
        assertEquals("asha@example.com", user.getEmail());
        assertNotEquals("Secret123", user.getPasswordHash());
        assertTrue(encoder.matches("Secret123", user.getPasswordHash()));
        assertEquals(UserStatus.ACTIVE, user.getStatus());
        assertEquals("Asia/Kolkata", user.getTimezone());
    }

    @Test
    void registerRejectsDuplicateEmail() {
        when(users.existsByEmail("asha@example.com")).thenReturn(true);
        assertThrows(ConflictException.class,
                () -> service.register(new RegisterRequest("Asha", "asha@example.com", "Secret123", null)));
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void registerRejectsUnknownTimezone() {
        assertThrows(BusinessRuleException.class,
                () -> service.register(new RegisterRequest("Asha", "asha@example.com", "Secret123", "Mars/Olympus")));
    }

    @Test
    void registerRejectsPasswordLongerThan72Bytes() {
        String tooLong = "a1" + "x".repeat(80);
        assertThrows(BusinessRuleException.class,
                () -> service.register(new RegisterRequest("Asha", "asha@example.com", tooLong, null)));
    }

    // ---------------- login

    @Test
    void loginSucceedsAndRecordsActivity() {
        existingUser("Secret123", UserStatus.ACTIVE);
        AuthResponse response = service.login(new LoginRequest("ASHA@example.com", "Secret123"), CLIENT);

        assertEquals("Bearer", response.tokenType());
        assertEquals("raw-refresh-token", response.refreshToken());
        assertFalse(response.accessToken().isBlank());
        ArgumentCaptor<LoginActivity> rec = ArgumentCaptor.forClass(LoginActivity.class);
        verify(activity).save(rec.capture());
        assertTrue(rec.getValue().isSuccess());
    }

    @Test
    void loginWithWrongPasswordFailsWithGenericMessageAndIsRecorded() {
        existingUser("Secret123", UserStatus.ACTIVE);
        AuthenticationFailedException ex = assertThrows(AuthenticationFailedException.class,
                () -> service.login(new LoginRequest("asha@example.com", "WrongPass1"), CLIENT));
        assertEquals("Invalid email or password.", ex.getMessage());
        ArgumentCaptor<LoginActivity> rec = ArgumentCaptor.forClass(LoginActivity.class);
        verify(activity).save(rec.capture());
        assertFalse(rec.getValue().isSuccess());
        assertEquals("BAD_CREDENTIALS", rec.getValue().getFailureReason());
    }

    @Test
    void loginWithUnknownEmailGivesSameMessageAsWrongPassword() {
        when(users.findByEmail(anyString())).thenReturn(Optional.empty());
        AuthenticationFailedException ex = assertThrows(AuthenticationFailedException.class,
                () -> service.login(new LoginRequest("nobody@example.com", "Secret123"), CLIENT));
        assertEquals("Invalid email or password.", ex.getMessage());
    }

    @Test
    void deactivatedAccountCannotLogIn() {
        existingUser("Secret123", UserStatus.DEACTIVATED);
        assertThrows(AccountDisabledException.class,
                () -> service.login(new LoginRequest("asha@example.com", "Secret123"), CLIENT));
        verify(refreshTokens, never()).issue(any(), anyString(), any());
    }

    @Test
    void unverifiedAccountCannotLogIn() {
        existingUser("Secret123", UserStatus.PENDING_VERIFICATION);
        assertThrows(AccountDisabledException.class,
                () -> service.login(new LoginRequest("asha@example.com", "Secret123"), CLIENT));
    }

    // ---------------- password reset

    @Test
    void forgotPasswordForUnknownEmailSendsNothingAndDoesNotFail() {
        when(users.findByEmail(anyString())).thenReturn(Optional.empty());
        service.forgotPassword("nobody@example.com");
        verify(email, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void forgotPasswordForKnownEmailSendsLink() {
        existingUser("Secret123", UserStatus.ACTIVE);
        service.forgotPassword("asha@example.com");
        verify(email).send(org.mockito.ArgumentMatchers.eq("asha@example.com"), anyString(),
                org.mockito.ArgumentMatchers.contains("/reset-password?token="));
    }

    @Test
    void resetPasswordWithUnknownTokenFails() {
        when(resetTokens.findByTokenHash(anyString())).thenReturn(Optional.empty());
        assertThrows(BusinessRuleException.class, () -> service.resetPassword("bad-token", "NewSecret123"));
        verify(refreshTokens, never()).revokeAllForUser(any());
    }
}
