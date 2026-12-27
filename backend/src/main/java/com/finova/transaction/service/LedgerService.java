package com.finova.transaction.service;

import com.finova.exception.BusinessRuleException;
import com.finova.transaction.domain.BalanceRules;
import com.finova.transaction.domain.LedgerEffect;
import com.finova.transaction.entity.LedgerEntry;
import com.finova.transaction.repository.LedgerEntryRepository;
import com.finova.wallet.entity.Wallet;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * The ONLY place where a wallet balance changes. Every change writes a ledger entry in the same database
 * transaction. The wallets passed in must already be locked (see WalletRepository.lockAllByUser).
 */
@Service
public class LedgerService {

    private final LedgerEntryRepository entries;

    public LedgerService(LedgerEntryRepository entries) {
        this.entries = entries;
    }

    /** Moves the money and records it. Does not check the new balances: call assertValid when ALL changes are done. */
    public void apply(Long transactionId, List<LedgerEffect> effects, Map<Long, Wallet> lockedWallets) {
        for (LedgerEffect effect : effects) {
            Wallet wallet = lockedWallets.get(effect.walletId());
            if (wallet == null) {
                throw new IllegalStateException("Wallet " + effect.walletId() + " is not locked for this change.");
            }
            BigDecimal newBalance = wallet.getBalance().add(effect.signedAmount());
            wallet.setBalance(newBalance);
            entries.save(new LedgerEntry(transactionId, wallet.getId(), effect.entryType(), effect.amount(), newBalance));
        }
    }

    /** Throws (and so rolls everything back) if any wallet ended in a balance that is not allowed. */
    public void assertValid(Collection<Wallet> wallets) {
        for (Wallet wallet : wallets) {
            BalanceRules.violation(wallet.getType(), wallet.getBalance(), wallet.getCreditLimit()).ifPresent(code -> {
                String message = "INSUFFICIENT_BALANCE".equals(code)
                        ? "Not enough balance in \"" + wallet.getName() + "\"."
                        : "This would go over the credit limit of \"" + wallet.getName() + "\".";
                throw new BusinessRuleException(code, message);
            });
        }
    }
}
