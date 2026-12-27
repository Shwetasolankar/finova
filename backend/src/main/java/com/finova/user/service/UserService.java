package com.finova.user.service;

import com.finova.admin.AuditLogService;
import com.finova.auth.dto.ClientInfo;
import com.finova.auth.repository.LoginActivityRepository;
import com.finova.auth.service.RefreshTokenService;
import com.finova.common.PageResponse;
import com.finova.exception.BusinessRuleException;
import com.finova.exception.ResourceNotFoundException;
import com.finova.user.dto.ChangePasswordRequest;
import com.finova.user.dto.LoginActivityResponse;
import com.finova.user.dto.UpdateProfileRequest;
import com.finova.user.dto.UserResponse;
import com.finova.user.entity.User;
import com.finova.user.entity.UserStatus;
import com.finova.user.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Currency;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The logged-in user's own profile: view, edit, change password, deactivate, delete, login history. */
@Service
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final RefreshTokenService refreshTokens;
    private final LoginActivityRepository loginActivity;
    private final AuditLogService audit;

    public UserService(UserRepository users, PasswordEncoder encoder, RefreshTokenService refreshTokens,
                       LoginActivityRepository loginActivity, AuditLogService audit) {
        this.users = users;
        this.encoder = encoder;
        this.refreshTokens = refreshTokens;
        this.loginActivity = loginActivity;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public UserResponse get(Long userId) {
        return UserResponse.from(find(userId));
    }

    /** The email cannot be changed here (it is the login name). */
    @Transactional
    public UserResponse updateProfile(Long userId, UpdateProfileRequest request, ClientInfo client) {
        User user = find(userId);
        user.setFullName(request.fullName().trim());
        user.setTimezone(validTimezone(request.timezone()));
        user.setCurrency(validCurrency(request.currency()));
        users.save(user);
        audit.record(userId, "PROFILE_UPDATED", "USER", userId, client.ipAddress());
        return UserResponse.from(user);
    }

    /** All login sessions end afterwards, so the user (and anybody else holding a token) must log in again. */
    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request, ClientInfo client) {
        User user = find(userId);
        requirePassword(user, request.currentPassword());
        if (request.currentPassword().equals(request.newPassword())) {
            throw new BusinessRuleException("PASSWORD_UNCHANGED", "The new password must be different from the current one.");
        }
        if (request.newPassword().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BusinessRuleException("PASSWORD_TOO_LONG", "Password is too long (maximum 72 bytes).");
        }
        user.setPasswordHash(encoder.encode(request.newPassword()));
        users.save(user);
        refreshTokens.revokeAllForUser(userId);
        audit.record(userId, "PASSWORD_CHANGED", "USER", userId, client.ipAddress());
    }

    /** The account (and all its data) is kept, but login and token refresh stop working. */
    @Transactional
    public void deactivate(Long userId, String password, ClientInfo client) {
        User user = find(userId);
        requirePassword(user, password);
        user.setStatus(UserStatus.DEACTIVATED);
        users.save(user);
        refreshTokens.revokeAllForUser(userId);
        audit.record(userId, "ACCOUNT_DEACTIVATED", "USER", userId, client.ipAddress());
    }

    /** Permanently deletes the user and everything they own (database cascades). */
    @Transactional
    public void deleteAccount(Long userId, String password, ClientInfo client) {
        User user = find(userId);
        requirePassword(user, password);
        audit.record(userId, "ACCOUNT_DELETED", "USER", userId, client.ipAddress());
        try {
            users.delete(user);
            users.flush();
        } catch (DataIntegrityViolationException e) {
            // Group records involve other people and are protected by the database (see docs/DATABASE.md).
            throw new BusinessRuleException("ACCOUNT_HAS_SHARED_DATA",
                    "This account is part of shared groups or expenses and cannot be deleted. You can deactivate it instead.");
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<LoginActivityResponse> loginHistory(Long userId, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 50));
        return PageResponse.from(loginActivity
                .findByUserIdOrderByCreatedAtDescIdDesc(userId, PageRequest.of(Math.max(page, 0), safeSize))
                .map(LoginActivityResponse::from));
    }

    // ----------------------------------------------------------------- helpers

    private User find(Long userId) {
        return users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found."));
    }

    private void requirePassword(User user, String rawPassword) {
        if (!encoder.matches(rawPassword, user.getPasswordHash())) {
            throw new BusinessRuleException("WRONG_PASSWORD", "The password you entered is incorrect.");
        }
    }

    private static String validTimezone(String timezone) {
        try {
            return ZoneId.of(timezone.trim()).getId();
        } catch (DateTimeException e) {
            throw new BusinessRuleException("INVALID_TIMEZONE", "Unknown timezone.");
        }
    }

    private static String validCurrency(String code) {
        try {
            return Currency.getInstance(code.trim().toUpperCase(Locale.ROOT)).getCurrencyCode();
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("INVALID_CURRENCY", "Unknown currency code.");
        }
    }
}
