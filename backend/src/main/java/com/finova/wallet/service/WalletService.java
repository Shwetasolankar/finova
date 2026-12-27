package com.finova.wallet.service;

import com.finova.admin.AuditLogService;
import com.finova.exception.BusinessRuleException;
import com.finova.exception.ConflictException;
import com.finova.exception.ResourceNotFoundException;
import com.finova.transaction.domain.LedgerRules;
import com.finova.transaction.entity.Transaction;
import com.finova.transaction.entity.TransactionType;
import com.finova.transaction.repository.TransactionRepository;
import com.finova.transaction.service.LedgerService;
import com.finova.user.entity.User;
import com.finova.user.repository.UserRepository;
import com.finova.wallet.dto.CreateWalletRequest;
import com.finova.wallet.dto.UpdateWalletRequest;
import com.finova.wallet.dto.WalletResponse;
import com.finova.wallet.entity.Wallet;
import com.finova.wallet.entity.WalletType;
import com.finova.wallet.repository.WalletRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Create, rename, archive wallets. Every method only touches wallets of the given user. */
@Service
public class WalletService {

    private final WalletRepository wallets;
    private final UserRepository users;
    private final TransactionRepository transactions;
    private final LedgerService ledger;
    private final AuditLogService audit;
    private final Clock clock;

    public WalletService(WalletRepository wallets, UserRepository users, TransactionRepository transactions,
                         LedgerService ledger, AuditLogService audit, Clock clock) {
        this.wallets = wallets;
        this.users = users;
        this.transactions = transactions;
        this.ledger = ledger;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<WalletResponse> list(Long userId, boolean includeArchived) {
        List<Wallet> found = includeArchived
                ? wallets.findByUserIdOrderByArchivedAscNameAsc(userId)
                : wallets.findByUserIdAndArchivedFalseOrderByNameAsc(userId);
        return found.stream().map(WalletResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public WalletResponse get(Long userId, Long walletId) {
        return WalletResponse.from(wallets.findByIdAndUserId(walletId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet not found.")));
    }

    @Transactional
    public WalletResponse create(Long userId, CreateWalletRequest request, String ip) {
        User user = users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found."));
        String name = request.name().trim();
        if (name.isEmpty()) {
            throw new BusinessRuleException("INVALID_NAME", "Wallet name is required.");
        }
        if (wallets.existsByUserIdAndNameIgnoreCase(userId, name)) {
            throw nameTaken();
        }
        boolean creditCard = request.type() == WalletType.CREDIT_CARD;
        if (request.creditLimit() != null && !creditCard) {
            throw new BusinessRuleException("CREDIT_LIMIT_NOT_ALLOWED", "Only credit cards have a credit limit.");
        }
        BigDecimal initial = request.initialBalance() == null ? BigDecimal.ZERO : request.initialBalance().setScale(2, RoundingMode.UNNECESSARY);
        if (initial.signum() < 0 && !creditCard) {
            throw new BusinessRuleException("NEGATIVE_BALANCE_NOT_ALLOWED", "Only a credit card can start with a negative balance (money owed).");
        }
        String currency = request.currency() == null ? user.getCurrency() : validCurrency(request.currency());

        Wallet wallet = new Wallet(userId, name, request.type(), currency,
                request.creditLimit() == null ? null : request.creditLimit().setScale(2, RoundingMode.UNNECESSARY));
        try {
            wallet = wallets.saveAndFlush(wallet);
        } catch (DataIntegrityViolationException e) { // same name created twice at the same moment
            throw nameTaken();
        }

        if (initial.signum() != 0) {
            // The starting money is a real ledger entry, so balance = SUM(ledger) from the very first moment.
            Transaction opening = new Transaction(userId, TransactionType.OPENING);
            opening.setWalletId(wallet.getId());
            opening.setAmount(initial.abs());
            opening.setDescription("Opening balance");
            opening.setOccurredAt(clock.instant());
            opening = transactions.save(opening);
            ledger.apply(opening.getId(), List.of(LedgerRules.openingEffect(wallet.getId(), initial)),
                    Map.of(wallet.getId(), wallet));
            ledger.assertValid(List.of(wallet));
        }
        audit.record(userId, "WALLET_CREATED", "WALLET", wallet.getId(), ip);
        return WalletResponse.from(wallet);
    }

    @Transactional
    public WalletResponse update(Long userId, Long walletId, UpdateWalletRequest request, String ip) {
        Wallet wallet = lock(userId, walletId);
        String name = request.name().trim();
        if (name.isEmpty()) {
            throw new BusinessRuleException("INVALID_NAME", "Wallet name is required.");
        }
        if (!name.equalsIgnoreCase(wallet.getName()) && wallets.existsByUserIdAndNameIgnoreCase(userId, name)) {
            throw nameTaken();
        }
        if (request.creditLimit() != null && wallet.getType() != WalletType.CREDIT_CARD) {
            throw new BusinessRuleException("CREDIT_LIMIT_NOT_ALLOWED", "Only credit cards have a credit limit.");
        }
        wallet.setName(name);
        if (wallet.getType() == WalletType.CREDIT_CARD) {
            wallet.setCreditLimit(request.creditLimit() == null ? null : request.creditLimit().setScale(2, RoundingMode.UNNECESSARY));
            ledger.assertValid(List.of(wallet)); // a new limit must still cover what is owed
        }
        try {
            wallets.flush();
        } catch (DataIntegrityViolationException e) {
            throw nameTaken();
        }
        audit.record(userId, "WALLET_UPDATED", "WALLET", walletId, ip);
        return WalletResponse.from(wallet);
    }

    /** A wallet must be empty before it is archived, otherwise its money would silently vanish from the totals. */
    @Transactional
    public WalletResponse archive(Long userId, Long walletId, String ip) {
        Wallet wallet = lock(userId, walletId);
        if (wallet.getBalance().signum() != 0) {
            throw new BusinessRuleException("WALLET_NOT_EMPTY",
                    "Move or spend the remaining balance before archiving \"" + wallet.getName() + "\".");
        }
        wallet.setArchived(true);
        audit.record(userId, "WALLET_ARCHIVED", "WALLET", walletId, ip);
        return WalletResponse.from(wallet);
    }

    @Transactional
    public WalletResponse unarchive(Long userId, Long walletId, String ip) {
        Wallet wallet = lock(userId, walletId);
        wallet.setArchived(false);
        audit.record(userId, "WALLET_UNARCHIVED", "WALLET", walletId, ip);
        return WalletResponse.from(wallet);
    }

    private Wallet lock(Long userId, Long walletId) {
        List<Wallet> found = wallets.lockAllByUser(userId, List.of(walletId));
        if (found.isEmpty()) {
            throw new ResourceNotFoundException("Wallet not found.");
        }
        return found.get(0);
    }

    private static ConflictException nameTaken() {
        return new ConflictException("WALLET_NAME_TAKEN", "You already have a wallet with this name.");
    }

    private static String validCurrency(String code) {
        try {
            return Currency.getInstance(code.trim().toUpperCase(Locale.ROOT)).getCurrencyCode();
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("INVALID_CURRENCY", "Unknown currency code.");
        }
    }
}
