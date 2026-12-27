package com.finova.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.finova.admin.AuditLogService;
import com.finova.auth.dto.ClientInfo;
import com.finova.auth.repository.LoginActivityRepository;
import com.finova.auth.service.RefreshTokenService;
import com.finova.exception.BusinessRuleException;
import com.finova.user.dto.ChangePasswordRequest;
import com.finova.user.dto.UpdateProfileRequest;
import com.finova.user.dto.UserResponse;
import com.finova.user.entity.User;
import com.finova.user.entity.UserStatus;
import com.finova.user.repository.UserRepository;
import com.finova.user.service.UserService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class UserServiceTest {

    private static final ClientInfo CLIENT = new ClientInfo("127.0.0.1", "test");

    private UserRepository users;
    private RefreshTokenService refreshTokens;
    private AuditLogService audit;
    private PasswordEncoder encoder;
    private UserService service;
    private User user;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        refreshTokens = mock(RefreshTokenService.class);
        audit = mock(AuditLogService.class);
        encoder = new BCryptPasswordEncoder(4);
        service = new UserService(users, encoder, refreshTokens, mock(LoginActivityRepository.class), audit);

        user = new User();
        user.setEmail("asha@example.com");
        user.setFullName("Asha");
        user.setPasswordHash(encoder.encode("Secret123"));
        user.setStatus(UserStatus.ACTIVE);
        when(users.findById(1L)).thenReturn(Optional.of(user));
    }

    @Test
    void updateProfileChangesNameTimezoneAndCurrencyAndWritesAudit() {
        UserResponse r = service.updateProfile(1L, new UpdateProfileRequest("  Asha Patil ", "Europe/London", "usd"), CLIENT);
        assertEquals("Asha Patil", r.fullName());
        assertEquals("Europe/London", r.timezone());
        assertEquals("USD", r.currency());
        verify(audit).record(1L, "PROFILE_UPDATED", "USER", 1L, "127.0.0.1");
    }

    @Test
    void updateProfileRejectsUnknownTimezoneAndCurrency() {
        assertThrows(BusinessRuleException.class,
                () -> service.updateProfile(1L, new UpdateProfileRequest("Asha", "Mars/Base", "INR"), CLIENT));
        assertThrows(BusinessRuleException.class,
                () -> service.updateProfile(1L, new UpdateProfileRequest("Asha", "Asia/Kolkata", "XXQ"), CLIENT));
        verify(users, never()).save(any());
    }

    @Test
    void changePasswordNeedsCorrectCurrentPassword() {
        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> service.changePassword(1L, new ChangePasswordRequest("WrongPass1", "NewSecret456"), CLIENT));
        assertEquals("WRONG_PASSWORD", ex.getCode());
        verify(refreshTokens, never()).revokeAllForUser(any());
    }

    @Test
    void changePasswordStoresNewHashAndEndsAllSessions() {
        String oldHash = user.getPasswordHash();
        service.changePassword(1L, new ChangePasswordRequest("Secret123", "NewSecret456"), CLIENT);
        assertNotEquals(oldHash, user.getPasswordHash());
        assertTrue(encoder.matches("NewSecret456", user.getPasswordHash()));
        verify(refreshTokens).revokeAllForUser(1L);
        verify(audit).record(1L, "PASSWORD_CHANGED", "USER", 1L, "127.0.0.1");
    }

    @Test
    void changePasswordRejectsSamePassword() {
        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> service.changePassword(1L, new ChangePasswordRequest("Secret123", "Secret123"), CLIENT));
        assertEquals("PASSWORD_UNCHANGED", ex.getCode());
    }

    @Test
    void deactivateNeedsPasswordThenBlocksAccountAndSessions() {
        assertThrows(BusinessRuleException.class, () -> service.deactivate(1L, "WrongPass1", CLIENT));
        assertEquals(UserStatus.ACTIVE, user.getStatus());

        service.deactivate(1L, "Secret123", CLIENT);
        assertEquals(UserStatus.DEACTIVATED, user.getStatus());
        verify(refreshTokens).revokeAllForUser(1L);
    }

    @Test
    void deleteAccountNeedsPassword() {
        assertThrows(BusinessRuleException.class, () -> service.deleteAccount(1L, "WrongPass1", CLIENT));
        verify(users, never()).delete(any());
    }

    @Test
    void deleteAccountRemovesUser() {
        service.deleteAccount(1L, "Secret123", CLIENT);
        verify(users).delete(user);
        verify(audit).record(1L, "ACCOUNT_DELETED", "USER", 1L, "127.0.0.1");
    }

    @Test
    void deleteAccountIsBlockedWhenGroupDataExists() {
        doThrow(new DataIntegrityViolationException("fk")).when(users).flush();
        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> service.deleteAccount(1L, "Secret123", CLIENT));
        assertEquals("ACCOUNT_HAS_SHARED_DATA", ex.getCode());
    }
}
