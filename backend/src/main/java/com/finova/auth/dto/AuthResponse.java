package com.finova.auth.dto;

import com.finova.user.dto.UserResponse;

public record AuthResponse(String accessToken, String refreshToken, String tokenType, long expiresInSeconds,
                           UserResponse user) {
}
