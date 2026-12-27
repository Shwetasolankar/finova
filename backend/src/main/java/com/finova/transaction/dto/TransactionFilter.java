package com.finova.transaction.dto;

import com.finova.transaction.entity.TransactionType;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Optional search conditions. from/to are dates in the USER's timezone (to is inclusive). */
public record TransactionFilter(TransactionType type, Long walletId, Long categoryId, LocalDate from, LocalDate to,
                                BigDecimal minAmount, BigDecimal maxAmount, String q) {
}
