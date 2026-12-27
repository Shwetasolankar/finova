package com.finova.transaction.domain;

import com.finova.wallet.entity.WalletType;
import java.math.BigDecimal;
import java.util.Optional;

/**
 * Which balances are allowed.
 *  - Normal wallets (cash, bank, UPI, custom) can never go below zero.
 *  - A credit card may go negative (= money owed) but not beyond its credit limit, if one is set.
 * The database enforces the first rule as well (check constraint ck_wallet_balance) as a last safety net.
 */
public final class BalanceRules {

    private BalanceRules() {}

    /** @return an error code if this balance is not allowed, otherwise empty */
    public static Optional<String> violation(WalletType type, BigDecimal balance, BigDecimal creditLimit) {
        if (type == WalletType.CREDIT_CARD) {
            if (creditLimit != null && balance.compareTo(creditLimit.negate()) < 0) {
                return Optional.of("CREDIT_LIMIT_EXCEEDED");
            }
            return Optional.empty();
        }
        return balance.signum() < 0 ? Optional.of("INSUFFICIENT_BALANCE") : Optional.empty();
    }
}
