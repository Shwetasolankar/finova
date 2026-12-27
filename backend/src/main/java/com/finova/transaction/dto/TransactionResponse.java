package com.finova.transaction.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record TransactionResponse(Long id, String type, Long walletId, String walletName, Long toWalletId,
                                  String toWalletName, Long categoryId, String categoryName, String categoryColor,
                                  BigDecimal amount, String description, String merchant, String paymentMethod,
                                  String notes, Instant occurredAt, Instant createdAt) {
}
