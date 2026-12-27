package com.finova.wallet.dto;

import com.finova.wallet.entity.WalletType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * initialBalance = money already in the wallet (for a credit card: a NEGATIVE number = amount currently owed).
 * creditLimit is only for credit cards.
 */
public record CreateWalletRequest(
        @NotBlank(message = "Wallet name is required.") @Size(max = 80, message = "Name is too long.") String name,
        @NotNull(message = "Wallet type is required.") WalletType type,
        @Pattern(regexp = "^[A-Za-z]{3}$", message = "Currency must be a 3-letter code such as INR.") String currency,
        @Digits(integer = 15, fraction = 2, message = "Use at most 2 decimal places.") BigDecimal initialBalance,
        @DecimalMin(value = "0.00", message = "Credit limit cannot be negative.")
        @Digits(integer = 15, fraction = 2, message = "Use at most 2 decimal places.") BigDecimal creditLimit) {
}
