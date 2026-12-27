package com.finova.transaction.service;

import com.finova.transaction.domain.DateRanges;
import com.finova.transaction.domain.LikeEscaper;
import com.finova.transaction.dto.TransactionFilter;
import com.finova.transaction.entity.Transaction;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

/** Builds the dynamic WHERE clause for the transaction list. The user restriction is always the first condition. */
public final class TransactionSpecs {

    private TransactionSpecs() {}

    public static Specification<Transaction> build(Long userId, TransactionFilter f, ZoneId zone) {
        Specification<Transaction> spec = (root, query, cb) ->
                cb.and(cb.equal(root.get("userId"), userId), cb.isNull(root.get("deletedAt")));

        if (f.type() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("type"), f.type()));
        }
        if (f.walletId() != null) { // a transfer shows up for both its wallets
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.equal(root.get("walletId"), f.walletId()), cb.equal(root.get("toWalletId"), f.walletId())));
        }
        if (f.categoryId() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("categoryId"), f.categoryId()));
        }
        if (f.from() != null) {
            Instant start = DateRanges.startOfDay(f.from(), zone);
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.<Instant>get("occurredAt"), start));
        }
        if (f.to() != null) {
            Instant end = DateRanges.endExclusive(f.to(), zone);
            spec = spec.and((root, query, cb) -> cb.lessThan(root.<Instant>get("occurredAt"), end));
        }
        if (f.minAmount() != null) {
            BigDecimal min = f.minAmount();
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.<BigDecimal>get("amount"), min));
        }
        if (f.maxAmount() != null) {
            BigDecimal max = f.maxAmount();
            spec = spec.and((root, query, cb) -> cb.lessThanOrEqualTo(root.<BigDecimal>get("amount"), max));
        }
        if (f.q() != null && !f.q().isBlank()) {
            String pattern = "%" + LikeEscaper.escape(f.q().trim().toLowerCase(Locale.ROOT)) + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.<String>get("description")), pattern, '\\'),
                    cb.like(cb.lower(root.<String>get("merchant")), pattern, '\\'),
                    cb.like(cb.lower(root.<String>get("notes")), pattern, '\\')));
        }
        return spec;
    }
}
