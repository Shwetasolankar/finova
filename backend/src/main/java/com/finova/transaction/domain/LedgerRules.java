package com.finova.transaction.domain;

import com.finova.transaction.entity.EntryType;
import com.finova.transaction.entity.TransactionType;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * How each kind of transaction moves money:
 *   INCOME   -> 1 CREDIT on the wallet
 *   EXPENSE  -> 1 DEBIT on the wallet
 *   TRANSFER -> 1 DEBIT on the source wallet + 1 CREDIT of the SAME amount on the target wallet
 * A transfer therefore always nets to zero: it can never create or destroy money.
 */
public final class LedgerRules {

    private LedgerRules() {}

    public static List<LedgerEffect> effectsOf(TransactionType type, Long walletId, Long toWalletId, BigDecimal amount) {
        return switch (type) {
            case INCOME -> List.of(new LedgerEffect(walletId, EntryType.CREDIT, amount));
            case EXPENSE -> List.of(new LedgerEffect(walletId, EntryType.DEBIT, amount));
            case TRANSFER -> {
                if (toWalletId == null || toWalletId.equals(walletId)) {
                    throw new IllegalArgumentException("A transfer needs two different wallets.");
                }
                yield List.of(new LedgerEffect(walletId, EntryType.DEBIT, amount),
                        new LedgerEffect(toWalletId, EntryType.CREDIT, amount));
            }
            case OPENING -> throw new IllegalArgumentException("Use openingEffect for opening balances.");
        };
    }

    /** Opening balance: money in (credit) when positive, money owed (debit) when negative (credit cards). */
    public static LedgerEffect openingEffect(Long walletId, BigDecimal signedInitialBalance) {
        if (signedInitialBalance.signum() == 0) {
            throw new IllegalArgumentException("Nothing to record for a zero opening balance.");
        }
        return new LedgerEffect(walletId,
                signedInitialBalance.signum() > 0 ? EntryType.CREDIT : EntryType.DEBIT, signedInitialBalance.abs());
    }

    /** The opposite movements. Used to undo a transaction when it is edited or deleted. */
    public static List<LedgerEffect> reverse(List<LedgerEffect> effects) {
        List<LedgerEffect> out = new ArrayList<>();
        for (LedgerEffect e : effects) {
            out.add(e.reversed());
        }
        return out;
    }

    /** Total money created (+) or destroyed (-) by these movements. A transfer must give exactly zero. */
    public static BigDecimal netChange(List<LedgerEffect> effects) {
        BigDecimal sum = BigDecimal.ZERO;
        for (LedgerEffect e : effects) {
            sum = sum.add(e.signedAmount());
        }
        return sum;
    }
}
