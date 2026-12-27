package com.finova.transaction.dto;

import com.finova.transaction.entity.TransactionType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

/** Used to create and to edit. type is INCOME, EXPENSE or TRANSFER (toWalletId is only for TRANSFER). */
public record TransactionRequest(
        @NotNull(message = "Type is required.") TransactionType type,
        @NotNull(message = "Wallet is required.") Long walletId,
        Long toWalletId,
        Long categoryId,
        @NotNull(message = "Amount is required.")
        @DecimalMin(value = "0.01", message = "Amount must be greater than zero.")
        @Digits(integer = 15, fraction = 2, message = "Use at most 2 decimal places.") BigDecimal amount,
        @Size(max = 255, message = "Description is too long.") String description,
        @Size(max = 120, message = "Merchant is too long.") String merchant,
        @Size(max = 30, message = "Payment method is too long.") String paymentMethod,
        @Size(max = 2000, message = "Notes are too long.") String notes,
        @NotNull(message = "Date is required.") Instant occurredAt) {
}
