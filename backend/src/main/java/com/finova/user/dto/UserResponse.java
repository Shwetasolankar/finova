package com.finova.user.dto;

import com.finova.user.entity.Role;
import com.finova.user.entity.User;
import java.time.Instant;
import java.util.Set;
import java.util.stream.Collectors;

/** Safe view of a user. It never contains the password hash. */
public record UserResponse(Long id, String email, String fullName, String timezone, String currency,
                           String status, boolean emailVerified, Set<String> roles, Instant createdAt) {

    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getEmail(), u.getFullName(), u.getTimezone(), u.getCurrency(),
                u.getStatus().name(), u.isEmailVerified(),
                u.getRoles().stream().map(Role::getName).collect(Collectors.toSet()), u.getCreatedAt());
    }
}
