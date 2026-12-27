package com.finova.transaction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.finova.admin.AuditLogService;
import com.finova.category.entity.Category;
import com.finova.category.entity.CategoryKind;
import com.finova.category.repository.CategoryRepository;
import com.finova.exception.BusinessRuleException;
import com.finova.exception.ResourceNotFoundException;
import com.finova.transaction.dto.TransactionRequest;
import com.finova.transaction.entity.EntryType;
import com.finova.transaction.entity.LedgerEntry;
import com.finova.transaction.entity.Transaction;
import com.finova.transaction.entity.TransactionType;
import com.finova.transaction.repository.LedgerEntryRepository;
import com.finova.transaction.repository.TransactionRepository;
import com.finova.transaction.service.LedgerService;
import com.finova.transaction.service.TransactionService;
import com.finova.user.repository.UserRepository;
import com.finova.wallet.entity.Wallet;
import com.finova.wallet.entity.WalletType;
import com.finova.wallet.repository.WalletRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** Uses the REAL ledger and balance rules; only the database repositories are faked. */
class TransactionServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-15T07:00:00Z");
    private static final long USER = 1L;

    private TransactionRepository txRepo;
    private WalletRepository walletRepo;
    private CategoryRepository categoryRepo;
    private LedgerEntryRepository entryRepo;
    private TransactionService service;
    private final List<LedgerEntry> savedEntries = new ArrayList<>();
    private Wallet cash;
    private Wallet bank;

    private static BigDecimal d(String v) { return new BigDecimal(v); }

    private static Wallet wallet(long id, String name, WalletType type, String currency, String balance, String limit) {
        Wallet w = new Wallet(USER, name, type, currency, limit == null ? null : d(limit));
        ReflectionTestUtils.setField(w, "id", id);
        w.setBalance(d(balance));
        return w;
    }

    @BeforeEach
    void setUp() {
        txRepo = mock(TransactionRepository.class);
        walletRepo = mock(WalletRepository.class);
        categoryRepo = mock(CategoryRepository.class);
        entryRepo = mock(LedgerEntryRepository.class);
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        service = new TransactionService(txRepo, walletRepo, categoryRepo, mock(UserRepository.class),
                new LedgerService(entryRepo), mock(AuditLogService.class), clock);

        cash = wallet(1, "Cash", WalletType.CASH, "INR", "1000.00", null);
        bank = wallet(2, "Bank", WalletType.BANK, "INR", "0.00", null);
        when(walletRepo.lockAllByUser(eq(USER), anyCollection())).thenAnswer(inv -> {
            Collection<Long> ids = inv.getArgument(1);
            return List.of(cash, bank).stream().filter(w -> ids.contains(w.getId())).toList();
        });
        when(walletRepo.findAllById(any())).thenReturn(List.of(cash, bank));
        when(txRepo.save(any(Transaction.class))).thenAnswer(inv -> {
            Transaction t = inv.getArgument(0);
            if (t.getId() == null) { ReflectionTestUtils.setField(t, "id", 100L); }
            return t;
        });
        when(entryRepo.save(any(LedgerEntry.class))).thenAnswer(inv -> {
            savedEntries.add(inv.getArgument(0));
            return inv.getArgument(0);
        });
    }

    private TransactionRequest req(TransactionType type, long walletId, Long toWalletId, String amount) {
        return new TransactionRequest(type, walletId, toWalletId, null, d(amount), "test", null, null, null, NOW.minusSeconds(60));
    }

    private BigDecimal ledgerNet() {
        BigDecimal net = BigDecimal.ZERO;
        for (LedgerEntry e : savedEntries) {
            net = net.add(e.getEntryType() == EntryType.CREDIT ? e.getAmount() : e.getAmount().negate());
        }
        return net;
    }

    // ---------------------------------------------------------------- income / expense

    @Test
    void incomeAddsToTheWalletAndWritesOneCreditEntry() {
        service.create(USER, req(TransactionType.INCOME, 1, null, "500.50"), "ip");
        assertEquals(0, d("1500.50").compareTo(cash.getBalance()));
        assertEquals(1, savedEntries.size());
        assertEquals(EntryType.CREDIT, savedEntries.get(0).getEntryType());
        assertEquals(0, d("1500.50").compareTo(savedEntries.get(0).getBalanceAfter()));
    }

    @Test
    void expenseSubtractsFromTheWallet() {
        service.create(USER, req(TransactionType.EXPENSE, 1, null, "250.25"), "ip");
        assertEquals(0, d("749.75").compareTo(cash.getBalance()));
        assertEquals(EntryType.DEBIT, savedEntries.get(0).getEntryType());
    }

    @Test
    void expenseLargerThanTheBalanceIsRefused() {
        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> service.create(USER, req(TransactionType.EXPENSE, 1, null, "1000.01"), "ip"));
        assertEquals("INSUFFICIENT_BALANCE", ex.getCode());
    }

    @Test
    void creditCardMayGoNegativeUpToItsLimit() {
        Wallet card = wallet(3, "Card", WalletType.CREDIT_CARD, "INR", "0.00", "5000");
        when(walletRepo.lockAllByUser(eq(USER), anyCollection())).thenReturn(List.of(card));
        when(walletRepo.findAllById(any())).thenReturn(List.of(card));
        service.create(USER, req(TransactionType.EXPENSE, 3, null, "5000"), "ip");
        assertEquals(0, d("-5000.00").compareTo(card.getBalance()));
        assertThrows(BusinessRuleException.class, () -> service.create(USER, req(TransactionType.EXPENSE, 3, null, "0.01"), "ip"));
    }

    // ---------------------------------------------------------------- transfers

    @Test
    void transferMovesMoneyBetweenWalletsAndNeverCreatesMoney() {
        BigDecimal before = cash.getBalance().add(bank.getBalance());
        service.create(USER, req(TransactionType.TRANSFER, 1, 2L, "300.00"), "ip");

        assertEquals(0, d("700.00").compareTo(cash.getBalance()));
        assertEquals(0, d("300.00").compareTo(bank.getBalance()));
        assertEquals(0, before.compareTo(cash.getBalance().add(bank.getBalance())));   // total unchanged
        assertEquals(2, savedEntries.size());
        assertEquals(0, BigDecimal.ZERO.compareTo(ledgerNet()));                          // ledger balanced
    }

    @Test
    void transferWithNotEnoughMoneyIsRefused() {
        assertThrows(BusinessRuleException.class, () -> service.create(USER, req(TransactionType.TRANSFER, 2, 1L, "1"), "ip"));
    }

    @Test
    void transferNeedsTwoDifferentWallets() {
        assertEquals("SAME_WALLET", assertThrows(BusinessRuleException.class,
                () -> service.create(USER, req(TransactionType.TRANSFER, 1, 1L, "10"), "ip")).getCode());
        assertEquals("TARGET_WALLET_REQUIRED", assertThrows(BusinessRuleException.class,
                () -> service.create(USER, req(TransactionType.TRANSFER, 1, null, "10"), "ip")).getCode());
    }

    @Test
    void transferBetweenDifferentCurrenciesIsRefused() {
        bank = wallet(2, "Dollar", WalletType.BANK, "USD", "0.00", null);
        assertEquals("CURRENCY_MISMATCH", assertThrows(BusinessRuleException.class,
                () -> service.create(USER, req(TransactionType.TRANSFER, 1, 2L, "10"), "ip")).getCode());
    }

    // ---------------------------------------------------------------- validation and ownership

    @Test
    void anotherUsersWalletLooksLikeItDoesNotExist() {
        assertThrows(ResourceNotFoundException.class,
                () -> service.create(USER, req(TransactionType.EXPENSE, 99, null, "10"), "ip"));
    }

    @Test
    void archivedWalletCannotBeUsed() {
        cash.setArchived(true);
        assertEquals("WALLET_ARCHIVED", assertThrows(BusinessRuleException.class,
                () -> service.create(USER, req(TransactionType.EXPENSE, 1, null, "10"), "ip")).getCode());
    }

    @Test
    void futureDatesAreRefused() {
        TransactionRequest future = new TransactionRequest(TransactionType.EXPENSE, 1L, null, null, d("10"), null, null, null, null,
                NOW.plusSeconds(3 * 24 * 3600));
        assertEquals("INVALID_DATE", assertThrows(BusinessRuleException.class, () -> service.create(USER, future, "ip")).getCode());
    }

    @Test
    void openingTypeCannotBeCreatedThroughTheApi() {
        assertEquals("INVALID_TYPE", assertThrows(BusinessRuleException.class,
                () -> service.create(USER, req(TransactionType.OPENING, 1, null, "10"), "ip")).getCode());
    }

    @Test
    void categoryMustMatchTheTransactionType() {
        Category salary = mock(Category.class);
        when(salary.getKind()).thenReturn(CategoryKind.INCOME);
        when(salary.getName()).thenReturn("Salary");
        when(categoryRepo.findVisibleById(eq(7L), eq(USER))).thenReturn(Optional.of(salary));
        TransactionRequest r = new TransactionRequest(TransactionType.EXPENSE, 1L, null, 7L, d("10"), null, null, null, null, NOW);
        assertEquals("CATEGORY_KIND_MISMATCH", assertThrows(BusinessRuleException.class, () -> service.create(USER, r, "ip")).getCode());
    }

    // ---------------------------------------------------------------- edit and delete

    private Transaction existing(TransactionType type, long walletId, Long toWalletId, String amount) {
        Transaction t = new Transaction(USER, type);
        ReflectionTestUtils.setField(t, "id", 5L);
        t.setWalletId(walletId);
        t.setToWalletId(toWalletId);
        t.setAmount(d(amount));
        t.setOccurredAt(NOW.minusSeconds(3600));
        when(txRepo.findByIdAndUserIdAndDeletedAtIsNull(5L, USER)).thenReturn(Optional.of(t));
        return t;
    }

    @Test
    void editingAnExpenseUndoesTheOldAmountAndAppliesTheNewOne() {
        cash.setBalance(d("900.00"));                       // after an existing expense of 100
        Transaction t = existing(TransactionType.EXPENSE, 1, null, "100.00");
        service.update(USER, 5L, req(TransactionType.EXPENSE, 1, null, "250.00"), "ip");
        assertEquals(0, d("750.00").compareTo(cash.getBalance()));      // 1000 - 250
        assertEquals(0, d("250.00").compareTo(t.getAmount()));
        assertEquals(2, savedEntries.size());                           // one undo entry + one new entry
    }

    @Test
    void theTypeOfATransactionCannotBeChanged() {
        existing(TransactionType.EXPENSE, 1, null, "100.00");
        assertEquals("TYPE_CANNOT_CHANGE", assertThrows(BusinessRuleException.class,
                () -> service.update(USER, 5L, req(TransactionType.INCOME, 1, null, "100"), "ip")).getCode());
    }

    @Test
    void openingBalanceCannotBeEditedOrDeleted() {
        existing(TransactionType.OPENING, 1, null, "1000.00");
        assertEquals("OPENING_NOT_EDITABLE", assertThrows(BusinessRuleException.class,
                () -> service.update(USER, 5L, req(TransactionType.INCOME, 1, null, "5"), "ip")).getCode());
        assertEquals("OPENING_NOT_EDITABLE", assertThrows(BusinessRuleException.class,
                () -> service.delete(USER, 5L, "ip")).getCode());
    }

    @Test
    void deletingAnExpenseGivesTheMoneyBackAndMarksItDeleted() {
        cash.setBalance(d("900.00"));
        Transaction t = existing(TransactionType.EXPENSE, 1, null, "100.00");
        service.delete(USER, 5L, "ip");
        assertEquals(0, d("1000.00").compareTo(cash.getBalance()));
        assertNotNull(t.getDeletedAt());
    }

    @Test
    void deletingATransferPutsBothWalletsBack() {
        cash.setBalance(d("700.00"));
        bank.setBalance(d("300.00"));
        existing(TransactionType.TRANSFER, 1, 2L, "300.00");
        service.delete(USER, 5L, "ip");
        assertEquals(0, d("1000.00").compareTo(cash.getBalance()));
        assertEquals(0, BigDecimal.ZERO.compareTo(bank.getBalance()));
        assertEquals(0, BigDecimal.ZERO.compareTo(ledgerNet()));
    }

    @Test
    void deletingAnIncomeThatWasAlreadySpentIsRefused() {
        cash.setBalance(d("20.00"));                         // 500 income came in, 480 was spent since
        existing(TransactionType.INCOME, 1, null, "500.00");
        assertEquals("INSUFFICIENT_BALANCE", assertThrows(BusinessRuleException.class,
                () -> service.delete(USER, 5L, "ip")).getCode());
    }

    @Test
    void unknownTransactionIsNotFound() {
        when(txRepo.findByIdAndUserIdAndDeletedAtIsNull(anyLong(), anyLong())).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.delete(USER, 404L, "ip"));
        assertTrue(Map.of().isEmpty());
    }
}
