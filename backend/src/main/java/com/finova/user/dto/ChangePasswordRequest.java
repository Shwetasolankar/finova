package com.finova.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
        @NotBlank(message = "Current password is required.") @Size(max = 200) String currentPassword,
        @NotBlank(message = "New password is required.")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,72}$",
                 message = "Password must be 8-72 characters and contain a letter and a number.") String newPassword) {
}
