package com.finova.user.dto;

import com.finova.auth.entity.LoginActivity;
import java.time.Instant;

public record LoginActivityResponse(boolean success, String failureReason, String ipAddress, String userAgent,
                                    Instant createdAt) {

    public static LoginActivityResponse from(LoginActivity a) {
        return new LoginActivityResponse(a.isSuccess(), a.getFailureReason(), a.getIpAddress(), a.getUserAgent(),
                a.getCreatedAt());
    }
}
