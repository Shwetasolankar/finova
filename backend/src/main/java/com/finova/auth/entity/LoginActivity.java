package com.finova.auth.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;

/** One login attempt (successful or failed). Passwords are never stored here. */
@Entity
@Table(name = "login_activity")
public class LoginActivity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "email_attempt", nullable = false, length = 255)
    private String emailAttempt;

    @Column(nullable = false)
    private boolean success;

    @Column(name = "failure_reason", length = 60)
    private String failureReason;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    @Column(name = "user_agent", length = 255)
    private String userAgent;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LoginActivity() {}

    public LoginActivity(Long userId, String emailAttempt, boolean success, String failureReason,
                         String ipAddress, String userAgent) {
        this.userId = userId;
        this.emailAttempt = emailAttempt;
        this.success = success;
        this.failureReason = failureReason;
        this.ipAddress = ipAddress;
        this.userAgent = userAgent;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public boolean isSuccess() { return success; }
    public String getFailureReason() { return failureReason; }
    public Long getUserId() { return userId; }
    public String getIpAddress() { return ipAddress; }
    public String getUserAgent() { return userAgent; }
    public Instant getCreatedAt() { return createdAt; }
}
