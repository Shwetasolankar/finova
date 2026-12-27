package com.finova.auth.service;

import com.finova.auth.dto.AuthResponse;
import com.finova.auth.dto.ClientInfo;
import com.finova.auth.dto.LoginRequest;
import com.finova.auth.dto.RegisterRequest;
import com.finova.auth.entity.EmailVerificationToken;
import com.finova.auth.entity.LoginActivity;
import com.finova.auth.entity.PasswordResetToken;
import com.finova.auth.repository.EmailVerificationTokenRepository;
import com.finova.auth.repository.LoginActivityRepository;
import com.finova.auth.repository.PasswordResetTokenRepository;
import com.finova.exception.AccountDisabledException;
import com.finova.exception.AuthenticationFailedException;
import com.finova.exception.BusinessRuleException;
import com.finova.exception.ConflictException;
import com.finova.exception.ResourceNotFoundException;
import com.finova.security.JwtService;
import com.finova.user.dto.UserResponse;
import com.finova.user.entity.Role;
import com.finova.user.entity.User;
import com.finova.user.entity.UserStatus;
import com.finova.user.repository.RoleRepository;
import com.finova.user.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Registration, login, token refresh, logout, email verification and password reset. */
@Service
public class AuthService {

    private static final int BCRYPT_MAX_BYTES = 72;
    private static final String INVALID_LOGIN = "Invalid email or password.";
    private static final String INVALID_LINK = "This link is invalid or has expired.";

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final PasswordResetTokenRepository resetTokenRepository;
    private final EmailVerificationTokenRepository verificationTokenRepository;
    private final LoginActivityRepository loginActivityRepository;
    private final EmailSender emailSender;
    private final Clock clock;
    private final String frontendUrl;
    private final boolean requireEmailVerification;
    private final long resetTokenMinutes;
    private final long verificationTokenHours;
    /** Used to spend the same time on BCrypt when the email is unknown (stops "does this email exist?" timing tests). */
    private final String dummyHash;

    public AuthService(UserRepository userRepository, RoleRepository roleRepository, PasswordEncoder passwordEncoder,
                       JwtService jwtService, RefreshTokenService refreshTokenService,
                       PasswordResetTokenRepository resetTokenRepository,
                       EmailVerificationTokenRepository verificationTokenRepository,
                       LoginActivityRepository loginActivityRepository, EmailSender emailSender, Clock clock,
                       @Value("${finova.frontend-url:http://localhost:5173}") String frontendUrl,
                       @Value("${finova.auth.require-email-verification:false}") boolean requireEmailVerification,
                       @Value("${finova.auth.reset-token-minutes:30}") long resetTokenMinutes,
                       @Value("${finova.auth.verification-token-hours:24}") long verificationTokenHours) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.resetTokenRepository = resetTokenRepository;
        this.verificationTokenRepository = verificationTokenRepository;
        this.loginActivityRepository = loginActivityRepository;
        this.emailSender = emailSender;
        this.clock = clock;
        this.frontendUrl = frontendUrl;
        this.requireEmailVerification = requireEmailVerification;
        this.resetTokenMinutes = resetTokenMinutes;
        this.verificationTokenHours = verificationTokenHours;
        this.dummyHash = passwordEncoder.encode("finova-dummy-password");
    }

    // ---------------------------------------------------------------- register

    @Transactional
    public UserResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        checkPasswordLength(request.password());
        if (userRepository.existsByEmail(email)) {
            throw emailTaken();
        }
        Role userRole = roleRepository.findByName("USER")
                .orElseThrow(() -> new IllegalStateException("Role USER is missing. Run the database migrations."));

        User user = new User();
        user.setEmail(email);
        user.setFullName(request.fullName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setTimezone(resolveTimezone(request.timezone()));
        user.setStatus(requireEmailVerification ? UserStatus.PENDING_VERIFICATION : UserStatus.ACTIVE);
        user.getRoles().add(userRole);
        try {
            user = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) { // two people registered the same email at the same time
            throw emailTaken();
        }
        sendVerificationEmail(user);
        return UserResponse.from(user);
    }

    // ------------------------------------------------------------------- login

    // noRollbackFor: failed-login records must be saved even though we throw an exception.
    @Transactional(noRollbackFor = {AuthenticationFailedException.class, AccountDisabledException.class})
    public AuthResponse login(LoginRequest request, ClientInfo client) {
        String email = normalizeEmail(request.email());
        User user = userRepository.findByEmail(email).orElse(null);

        if (user == null) {
            passwordEncoder.matches(request.password(), dummyHash); // same cost as a real check
            recordLogin(null, email, false, "BAD_CREDENTIALS", client);
            throw new AuthenticationFailedException(INVALID_LOGIN);
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            recordLogin(user.getId(), email, false, "BAD_CREDENTIALS", client);
            throw new AuthenticationFailedException(INVALID_LOGIN);
        }
        // Status is only revealed after the password is correct.
        if (user.getStatus() == UserStatus.DEACTIVATED) {
            recordLogin(user.getId(), email, false, "DEACTIVATED", client);
            throw new AccountDisabledException("ACCOUNT_DEACTIVATED", "This account has been deactivated.");
        }
        if (user.getStatus() == UserStatus.PENDING_VERIFICATION) {
            recordLogin(user.getId(), email, false, "UNVERIFIED", client);
            throw new AccountDisabledException("EMAIL_NOT_VERIFIED", "Please verify your email address before logging in.");
        }
        recordLogin(user.getId(), email, true, null, client);
        String refreshToken = refreshTokenService.issue(user.getId(), UUID.randomUUID().toString(), client);
        return buildAuthResponse(user, refreshToken);
    }

    // ----------------------------------------------------------------- refresh

    @Transactional(noRollbackFor = AuthenticationFailedException.class)
    public AuthResponse refresh(String rawRefreshToken, ClientInfo client) {
        RefreshTokenService.Rotation rotation = refreshTokenService.rotate(rawRefreshToken, client);
        User user = userRepository.findById(rotation.userId())
                .orElseThrow(() -> new AuthenticationFailedException("Invalid refresh token. Please log in again."));
        if (user.getStatus() != UserStatus.ACTIVE) { // deactivated since the last login
            refreshTokenService.revokeAllForUser(user.getId());
            throw new AuthenticationFailedException("Your session is no longer valid. Please log in again.");
        }
        return buildAuthResponse(user, rotation.newRawToken());
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokenService.revoke(rawRefreshToken);
    }

    // ------------------------------------------------------------ current user

    @Transactional(readOnly = true)
    public UserResponse currentUser(Long userId) {
        return userRepository.findById(userId)
                .map(UserResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
    }

    // -------------------------------------------------------- email verification

    @Transactional
    public void verifyEmail(String rawToken) {
        Instant now = clock.instant();
        EmailVerificationToken token = verificationTokenRepository.findByTokenHash(TokenUtil.sha256(rawToken))
                .filter(t -> t.getUsedAt() == null && t.getExpiresAt().isAfter(now))
                .orElseThrow(() -> new BusinessRuleException("INVALID_TOKEN", INVALID_LINK));
        User user = userRepository.findById(token.getUserId())
                .orElseThrow(() -> new BusinessRuleException("INVALID_TOKEN", INVALID_LINK));
        user.setEmailVerified(true);
        if (user.getStatus() == UserStatus.PENDING_VERIFICATION) {
            user.setStatus(UserStatus.ACTIVE);
        }
        token.setUsedAt(now);
        userRepository.save(user);
        verificationTokenRepository.save(token);
    }

    // ---------------------------------------------------------- password reset

    /** Always looks successful to the caller, so nobody can discover which emails are registered. */
    @Transactional
    public void forgotPassword(String emailInput) {
        String email = normalizeEmail(emailInput);
        userRepository.findByEmail(email)
                .filter(u -> u.getStatus() != UserStatus.DEACTIVATED)
                .ifPresent(user -> {
                    Instant now = clock.instant();
                    resetTokenRepository.invalidateUnused(user.getId(), now);
                    String raw = TokenUtil.newToken();
                    resetTokenRepository.save(new PasswordResetToken(user.getId(), TokenUtil.sha256(raw),
                            now.plus(Duration.ofMinutes(resetTokenMinutes))));
                    emailSender.send(user.getEmail(), "Reset your FINOVA password",
                            "Hi " + user.getFullName() + ",\n\nUse this link to choose a new password (valid for "
                                    + resetTokenMinutes + " minutes):\n" + frontendUrl + "/reset-password?token=" + raw
                                    + "\n\nIf you did not ask for this, you can ignore this email.");
                });
    }

    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        checkPasswordLength(newPassword);
        Instant now = clock.instant();
        PasswordResetToken token = resetTokenRepository.findByTokenHash(TokenUtil.sha256(rawToken))
                .filter(t -> t.getUsedAt() == null && t.getExpiresAt().isAfter(now))
                .orElseThrow(() -> new BusinessRuleException("INVALID_TOKEN", INVALID_LINK));
        User user = userRepository.findById(token.getUserId())
                .orElseThrow(() -> new BusinessRuleException("INVALID_TOKEN", INVALID_LINK));
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        token.setUsedAt(now);
        userRepository.save(user);
        resetTokenRepository.save(token);
        refreshTokenService.revokeAllForUser(user.getId()); // log out everywhere
    }

    // ----------------------------------------------------------------- helpers

    private AuthResponse buildAuthResponse(User user, String refreshToken) {
        Set<String> roleNames = user.getRoles().stream().map(Role::getName).collect(java.util.stream.Collectors.toSet());
        String accessToken = jwtService.createAccessToken(user.getId(), user.getEmail(), roleNames);
        return new AuthResponse(accessToken, refreshToken, "Bearer", jwtService.accessTtlSeconds(),
                UserResponse.from(user));
    }

    private void sendVerificationEmail(User user) {
        String raw = TokenUtil.newToken();
        verificationTokenRepository.save(new EmailVerificationToken(user.getId(), TokenUtil.sha256(raw),
                clock.instant().plus(Duration.ofHours(verificationTokenHours))));
        emailSender.send(user.getEmail(), "Verify your FINOVA email",
                "Welcome to FINOVA, " + user.getFullName() + "!\n\nConfirm your email address:\n"
                        + frontendUrl + "/verify-email?token=" + raw);
    }

    private void recordLogin(Long userId, String email, boolean success, String reason, ClientInfo client) {
        loginActivityRepository.save(new LoginActivity(userId, email, success, reason,
                client.ipAddress(), client.userAgent()));
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    /** BCrypt only uses the first 72 bytes, so longer passwords are rejected instead of silently cut. */
    private static void checkPasswordLength(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw new BusinessRuleException("PASSWORD_TOO_LONG", "Password is too long (maximum 72 bytes).");
        }
    }

    private static String resolveTimezone(String timezone) {
        if (timezone == null || timezone.isBlank()) {
            return "Asia/Kolkata";
        }
        try {
            return ZoneId.of(timezone.trim()).getId();
        } catch (DateTimeException e) {
            throw new BusinessRuleException("INVALID_TIMEZONE", "Unknown timezone.");
        }
    }

    private static ConflictException emailTaken() {
        return new ConflictException("EMAIL_TAKEN", "An account with this email already exists.");
    }
}
