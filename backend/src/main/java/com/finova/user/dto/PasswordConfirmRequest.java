package com.finova.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Used for dangerous actions (deactivate / delete): the user must type their password again. */
public record PasswordConfirmRequest(@NotBlank(message = "Password is required.") @Size(max = 200) String password) {
}
