package com.finova.transaction.domain;

import com.finova.transaction.entity.EntryType;
import java.math.BigDecimal;

/** One ledger movement: "put {amount} into / take {amount} out of wallet {walletId}". Amount is always positive. */
public record LedgerEffect(Long walletId, EntryType entryType, BigDecimal amount) {

    public LedgerEffect {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Ledger amount must be positive.");
        }
    }

    /** +amount for a credit, -amount for a debit. */
    public BigDecimal signedAmount() {
        return entryType == EntryType.CREDIT ? amount : amount.negate();
    }

    public LedgerEffect reversed() {
        return new LedgerEffect(walletId, entryType == EntryType.CREDIT ? EntryType.DEBIT : EntryType.CREDIT, amount);
    }
}
