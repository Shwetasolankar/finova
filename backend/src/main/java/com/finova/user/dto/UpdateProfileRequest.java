package com.finova.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @NotBlank(message = "Full name is required.") @Size(max = 120, message = "Full name is too long.") String fullName,
        @NotBlank(message = "Timezone is required.") @Size(max = 60, message = "Timezone is too long.") String timezone,
        @NotBlank(message = "Currency is required.")
        @Pattern(regexp = "^[A-Za-z]{3}$", message = "Currency must be a 3-letter code such as INR.") String currency) {
}
