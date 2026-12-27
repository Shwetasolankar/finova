package com.finova.transaction.service;

import com.finova.admin.AuditLogService;
import com.finova.category.entity.Category;
import com.finova.category.entity.CategoryKind;
import com.finova.category.repository.CategoryRepository;
import com.finova.common.PageResponse;
import com.finova.exception.BusinessRuleException;
import com.finova.exception.ResourceNotFoundException;
import com.finova.transaction.domain.LedgerEffect;
import com.finova.transaction.domain.LedgerRules;
import com.finova.transaction.dto.TransactionFilter;
import com.finova.transaction.dto.TransactionRequest;
import com.finova.transaction.dto.TransactionResponse;
import com.finova.transaction.entity.Transaction;
import com.finova.transaction.entity.TransactionType;
import com.finova.transaction.repository.TransactionRepository;
import com.finova.user.entity.User;
import com.finova.user.repository.UserRepository;
import com.finova.wallet.entity.Wallet;
import com.finova.wallet.repository.WalletRepository;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Income, expenses and transfers.
 *
 * Every change follows the same safe recipe inside ONE database transaction:
 *   1. lock the affected wallets (SELECT ... FOR UPDATE, ordered by id)
 *   2. undo the old effect (edit/delete) and/or apply the new effect through the LedgerService
 *   3. check that every touched wallet ended in an allowed balance
 * If anything fails, the whole database transaction rolls back, so balances and ledger can never disagree.
 */
@Service
public class TransactionService {

    private static final Instant EARLIEST = Instant.parse("2000-01-01T00:00:00Z");
    private static final Set<String> SORT_FIELDS = Set.of("occurredAt", "amount", "createdAt");

    private final TransactionRepository transactions;
    private final WalletRepository wallets;
    private final CategoryRepository categories;
    private final UserRepository users;
    private final LedgerService ledger;
    private final AuditLogService audit;
    private final Clock clock;

    public TransactionService(TransactionRepository transactions, WalletRepository wallets, CategoryRepository categories,
                              UserRepository users, LedgerService ledger, AuditLogService audit, Clock clock) {
        this.transactions = transactions;
        this.wallets = wallets;
        this.categories = categories;
        this.users = users;
        this.ledger = ledger;
        this.audit = audit;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ create

    @Transactional
    public TransactionResponse create(Long userId, TransactionRequest request, String ip) {
        validate(request, request.type());
        Map<Long, Wallet> locked = lockWallets(userId, walletIds(request));
        checkWalletsUsable(request, locked);
        resolveCategory(userId, request);

        Transaction tx = new Transaction(userId, request.type());
        fill(tx, request);
        tx = transactions.save(tx);

        ledger.apply(tx.getId(), LedgerRules.effectsOf(tx.getType(), tx.getWalletId(), tx.getToWalletId(), tx.getAmount()), locked);
        ledger.assertValid(locked.values());
        audit.record(userId, "TRANSACTION_CREATED", "TRANSACTION", tx.getId(), ip);
        return toResponses(userId, List.of(tx)).get(0);
    }

    // ------------------------------------------------------------------ update

    /** The type cannot change. The old effect is undone and the new one applied, then balances are checked. */
    @Transactional
    public TransactionResponse update(Long userId, Long id, TransactionRequest request, String ip) {
        Transaction tx = find(userId, id);
        if (tx.getType() == TransactionType.OPENING) {
            throw new BusinessRuleException("OPENING_NOT_EDITABLE", "The opening balance of a wallet cannot be edited.");
        }
        if (request.type() != tx.getType()) {
            throw new BusinessRuleException("TYPE_CANNOT_CHANGE", "The type of a transaction cannot be changed. Delete it and add a new one.");
        }
        validate(request, tx.getType());

        Set<Long> ids = new LinkedHashSet<>(walletIds(request));
        ids.add(tx.getWalletId());
        if (tx.getToWalletId() != null) {
            ids.add(tx.getToWalletId());
        }
        Map<Long, Wallet> locked = lockWallets(userId, ids);
        checkWalletsUsable(request, locked);
        resolveCategory(userId, request);

        List<LedgerEffect> undo = LedgerRules.reverse(
                LedgerRules.effectsOf(tx.getType(), tx.getWalletId(), tx.getToWalletId(), tx.getAmount()));
        ledger.apply(tx.getId(), undo, locked);

        fill(tx, request);
        ledger.apply(tx.getId(), LedgerRules.effectsOf(tx.getType(), tx.getWalletId(), tx.getToWalletId(), tx.getAmount()), locked);
        ledger.assertValid(locked.values());
        audit.record(userId, "TRANSACTION_UPDATED", "TRANSACTION", tx.getId(), ip);
        return toResponses(userId, List.of(tx)).get(0);
    }

    // ------------------------------------------------------------------ delete

    /**
     * Soft delete: the row stays (marked deleted) and the money movement is reversed in the ledger.
     * Refused when reversing would leave a wallet with a balance that is not allowed
     * (for example deleting an income whose money was already spent).
     */
    @Transactional
    public void delete(Long userId, Long id, String ip) {
        Transaction tx = find(userId, id);
        if (tx.getType() == TransactionType.OPENING) {
            throw new BusinessRuleException("OPENING_NOT_EDITABLE", "The opening balance of a wallet cannot be deleted.");
        }
        Set<Long> ids = new LinkedHashSet<>();
        ids.add(tx.getWalletId());
        if (tx.getToWalletId() != null) {
            ids.add(tx.getToWalletId());
        }
        Map<Long, Wallet> locked = lockWallets(userId, ids);

        ledger.apply(tx.getId(), LedgerRules.reverse(
                LedgerRules.effectsOf(tx.getType(), tx.getWalletId(), tx.getToWalletId(), tx.getAmount())), locked);
        ledger.assertValid(locked.values());
        tx.setDeletedAt(clock.instant());
        audit.record(userId, "TRANSACTION_DELETED", "TRANSACTION", tx.getId(), ip);
    }

    // ------------------------------------------------------------------ read

    @Transactional(readOnly = true)
    public TransactionResponse get(Long userId, Long id) {
        return toResponses(userId, List.of(find(userId, id))).get(0);
    }

    @Transactional(readOnly = true)
    public PageResponse<TransactionResponse> list(Long userId, TransactionFilter filter, int page, int size, String sort) {
        User user = users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found."));
        var pageable = PageRequest.of(Math.max(page, 0), Math.max(1, Math.min(size, 100)), parseSort(sort));
        var result = transactions.findAll(TransactionSpecs.build(userId, filter, ZoneId.of(user.getTimezone())), pageable);
        List<TransactionResponse> content = toResponses(userId, result.getContent());
        return new PageResponse<>(content, result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    // ------------------------------------------------------------------ helpers

    private Transaction find(Long userId, Long id) {
        return transactions.findByIdAndUserIdAndDeletedAtIsNull(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found."));
    }

    private void validate(TransactionRequest r, TransactionType type) {
        if (type == TransactionType.OPENING) {
            throw new BusinessRuleException("INVALID_TYPE", "Choose income, expense or transfer.");
        }
        if (type == TransactionType.TRANSFER) {
            if (r.toWalletId() == null) {
                throw new BusinessRuleException("TARGET_WALLET_REQUIRED", "Choose the wallet that receives the money.");
            }
            if (r.toWalletId().equals(r.walletId())) {
                throw new BusinessRuleException("SAME_WALLET", "Choose two different wallets.");
            }
            if (r.categoryId() != null) {
                throw new BusinessRuleException("CATEGORY_NOT_ALLOWED", "A transfer has no category.");
            }
        } else if (r.toWalletId() != null) {
            throw new BusinessRuleException("TARGET_WALLET_NOT_ALLOWED", "Only a transfer has a target wallet.");
        }
        Instant now = clock.instant();
        if (r.occurredAt().isAfter(now.plus(Duration.ofDays(1))) || r.occurredAt().isBefore(EARLIEST)) {
            throw new BusinessRuleException("INVALID_DATE", "The date is not valid. It cannot be in the future.");
        }
    }

    private static Set<Long> walletIds(TransactionRequest r) {
        Set<Long> ids = new LinkedHashSet<>();
        ids.add(r.walletId());
        if (r.toWalletId() != null) {
            ids.add(r.toWalletId());
        }
        return ids;
    }

    /** Locks the wallets. A wallet that does not exist or belongs to someone else looks the same: not found. */
    private Map<Long, Wallet> lockWallets(Long userId, Collection<Long> ids) {
        Set<Long> unique = new LinkedHashSet<>(ids);
        List<Wallet> found = wallets.lockAllByUser(userId, unique);
        if (found.size() != unique.size()) {
            throw new ResourceNotFoundException("Wallet not found.");
        }
        Map<Long, Wallet> map = new LinkedHashMap<>();
        found.forEach(w -> map.put(w.getId(), w));
        return map;
    }

    private void checkWalletsUsable(TransactionRequest r, Map<Long, Wallet> locked) {
        Wallet from = locked.get(r.walletId());
        if (from.isArchived()) {
            throw new BusinessRuleException("WALLET_ARCHIVED", "\"" + from.getName() + "\" is archived.");
        }
        if (r.toWalletId() != null) {
            Wallet to = locked.get(r.toWalletId());
            if (to.isArchived()) {
                throw new BusinessRuleException("WALLET_ARCHIVED", "\"" + to.getName() + "\" is archived.");
            }
            if (!to.getCurrency().equals(from.getCurrency())) {
                throw new BusinessRuleException("CURRENCY_MISMATCH", "Transfers between different currencies are not supported.");
            }
        }
    }

    private void resolveCategory(Long userId, TransactionRequest r) {
        if (r.categoryId() == null) {
            return;
        }
        Category category = categories.findVisibleById(r.categoryId(), userId)
                .orElseThrow(() -> new BusinessRuleException("INVALID_CATEGORY", "Choose a valid category."));
        boolean matches = (r.type() == TransactionType.INCOME && category.getKind() == CategoryKind.INCOME)
                || (r.type() == TransactionType.EXPENSE && category.getKind() == CategoryKind.EXPENSE);
        if (!matches) {
            throw new BusinessRuleException("CATEGORY_KIND_MISMATCH",
                    "\"" + category.getName() + "\" is not an " + r.type().name().toLowerCase() + " category.");
        }
    }

    private static void fill(Transaction tx, TransactionRequest r) {
        tx.setWalletId(r.walletId());
        tx.setToWalletId(r.toWalletId());
        tx.setCategoryId(r.categoryId());
        tx.setAmount(r.amount().setScale(2, RoundingMode.UNNECESSARY));
        tx.setDescription(clean(r.description()));
        tx.setMerchant(clean(r.merchant()));
        tx.setPaymentMethod(clean(r.paymentMethod()));
        tx.setNotes(clean(r.notes()));
        tx.setOccurredAt(r.occurredAt());
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static Sort parseSort(String sort) {
        String[] parts = sort == null ? new String[0] : sort.split(",");
        String field = parts.length > 0 ? parts[0].trim() : "occurredAt";
        if (!SORT_FIELDS.contains(field)) {
            field = "occurredAt";
        }
        boolean asc = parts.length > 1 && "asc".equalsIgnoreCase(parts[1].trim());
        Sort primary = asc ? Sort.by(field).ascending() : Sort.by(field).descending();
        return primary.and(Sort.by("id").descending()); // stable paging when values are equal
    }

    /** Adds wallet and category names. The ids all belong to this user's own transactions. */
    private List<TransactionResponse> toResponses(Long userId, List<Transaction> list) {
        Set<Long> walletIds = new HashSet<>();
        Set<Long> categoryIds = new HashSet<>();
        for (Transaction t : list) {
            walletIds.add(t.getWalletId());
            if (t.getToWalletId() != null) {
                walletIds.add(t.getToWalletId());
            }
            if (t.getCategoryId() != null) {
                categoryIds.add(t.getCategoryId());
            }
        }
        Map<Long, Wallet> walletById = new HashMap<>();
        wallets.findAllById(walletIds).forEach(w -> walletById.put(w.getId(), w));
        Map<Long, Category> categoryById = new HashMap<>();
        if (!categoryIds.isEmpty()) {
            categories.findAllVisibleByIds(categoryIds, userId).forEach(c -> categoryById.put(c.getId(), c));
        }
        return list.stream().map(t -> {
            Wallet w = walletById.get(t.getWalletId());
            Wallet to = t.getToWalletId() == null ? null : walletById.get(t.getToWalletId());
            Category c = t.getCategoryId() == null ? null : categoryById.get(t.getCategoryId());
            return new TransactionResponse(t.getId(), t.getType().name(), t.getWalletId(), w == null ? null : w.getName(),
                    t.getToWalletId(), to == null ? null : to.getName(), t.getCategoryId(),
                    c == null ? null : c.getName(), c == null ? null : c.getColor(),
                    t.getAmount().setScale(2, RoundingMode.HALF_EVEN), t.getDescription(), t.getMerchant(),
                    t.getPaymentMethod(), t.getNotes(), t.getOccurredAt(), t.getCreatedAt());
        }).toList();
    }
}
