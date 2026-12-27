package com.finova.wallet.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record UpdateWalletRequest(
        @NotBlank(message = "Wallet name is required.") @Size(max = 80, message = "Name is too long.") String name,
        @DecimalMin(value = "0.00", message = "Credit limit cannot be negative.")
        @Digits(integer = 15, fraction = 2, message = "Use at most 2 decimal places.") BigDecimal creditLimit) {
}
