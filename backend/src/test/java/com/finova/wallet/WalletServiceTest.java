package com.finova.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.finova.admin.AuditLogService;
import com.finova.exception.BusinessRuleException;
import com.finova.exception.ConflictException;
import com.finova.transaction.entity.EntryType;
import com.finova.transaction.entity.LedgerEntry;
import com.finova.transaction.entity.Transaction;
import com.finova.transaction.entity.TransactionType;
import com.finova.transaction.repository.LedgerEntryRepository;
import com.finova.transaction.repository.TransactionRepository;
import com.finova.transaction.service.LedgerService;
import com.finova.user.entity.User;
import com.finova.user.repository.UserRepository;
import com.finova.wallet.dto.CreateWalletRequest;
import com.finova.wallet.dto.WalletResponse;
import com.finova.wallet.entity.Wallet;
import com.finova.wallet.entity.WalletType;
import com.finova.wallet.repository.WalletRepository;
import com.finova.wallet.service.WalletService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

class WalletServiceTest {

    private static final long USER = 1L;

    private WalletRepository walletRepo;
    private TransactionRepository txRepo;
    private WalletService service;
    private final List<LedgerEntry> entries = new ArrayList<>();

    private static BigDecimal d(String v) { return new BigDecimal(v); }

    @BeforeEach
    void setUp() {
        walletRepo = mock(WalletRepository.class);
        txRepo = mock(TransactionRepository.class);
        UserRepository users = mock(UserRepository.class);
        LedgerEntryRepository entryRepo = mock(LedgerEntryRepository.class);
        User user = new User();
        user.setCurrency("INR");
        when(users.findById(USER)).thenReturn(Optional.of(user));
        when(walletRepo.saveAndFlush(any(Wallet.class))).thenAnswer(inv -> {
            Wallet w = inv.getArgument(0);
            ReflectionTestUtils.setField(w, "id", 10L);
            return w;
        });
        when(txRepo.save(any(Transaction.class))).thenAnswer(inv -> {
            Transaction t = inv.getArgument(0);
            ReflectionTestUtils.setField(t, "id", 50L);
            return t;
        });
        when(entryRepo.save(any(LedgerEntry.class))).thenAnswer(inv -> {
            entries.add(inv.getArgument(0));
            return inv.getArgument(0);
        });
        service = new WalletService(walletRepo, users, txRepo, new LedgerService(entryRepo), mock(AuditLogService.class),
                Clock.fixed(Instant.parse("2026-12-15T07:00:00Z"), ZoneOffset.UTC));
    }

    private CreateWalletRequest create(String name, WalletType type, String initial, String limit) {
        return new CreateWalletRequest(name, type, null, initial == null ? null : d(initial), limit == null ? null : d(limit));
    }

    @Test
    void walletWithoutMoneyHasNoOpeningEntry() {
        WalletResponse r = service.create(USER, create("  Cash ", WalletType.CASH, null, null), "ip");
        assertEquals("Cash", r.name());
        assertEquals("INR", r.currency());
        assertEquals(0, BigDecimal.ZERO.compareTo(r.balance()));
        verify(txRepo, never()).save(any());
        assertEquals(0, entries.size());
    }

    @Test
    void startingMoneyIsRecordedAsAnOpeningTransactionAndLedgerEntry() {
        WalletResponse r = service.create(USER, create("Bank", WalletType.BANK, "5000.50", null), "ip");
        assertEquals(0, d("5000.50").compareTo(r.balance()));
        ArgumentCaptor<Transaction> tx = ArgumentCaptor.forClass(Transaction.class);
        verify(txRepo).save(tx.capture());
        assertEquals(TransactionType.OPENING, tx.getValue().getType());
        assertEquals(1, entries.size());
        assertEquals(EntryType.CREDIT, entries.get(0).getEntryType());
        assertEquals(0, d("5000.50").compareTo(entries.get(0).getBalanceAfter()));
    }

    @Test
    void creditCardCanStartWithMoneyOwed() {
        WalletResponse r = service.create(USER, create("Card", WalletType.CREDIT_CARD, "-1200", "50000"), "ip");
        assertEquals(0, d("-1200.00").compareTo(r.balance()));
        assertEquals(EntryType.DEBIT, entries.get(0).getEntryType());
    }

    @Test
    void creditCardCannotStartBeyondItsLimit() {
        assertEquals("CREDIT_LIMIT_EXCEEDED", assertThrows(BusinessRuleException.class,
                () -> service.create(USER, create("Card", WalletType.CREDIT_CARD, "-60000", "50000"), "ip")).getCode());
    }

    @Test
    void onlyCreditCardsMayStartNegativeOrHaveALimit() {
        assertEquals("NEGATIVE_BALANCE_NOT_ALLOWED", assertThrows(BusinessRuleException.class,
                () -> service.create(USER, create("Cash", WalletType.CASH, "-5", null), "ip")).getCode());
        assertEquals("CREDIT_LIMIT_NOT_ALLOWED", assertThrows(BusinessRuleException.class,
                () -> service.create(USER, create("Cash", WalletType.CASH, null, "1000"), "ip")).getCode());
    }

    @Test
    void duplicateNameIsAConflict() {
        when(walletRepo.existsByUserIdAndNameIgnoreCase(USER, "Cash")).thenReturn(true);
        assertThrows(ConflictException.class, () -> service.create(USER, create("Cash", WalletType.CASH, null, null), "ip"));
        verify(walletRepo, never()).saveAndFlush(any());
    }

    @Test
    void walletWithMoneyCannotBeArchived() {
        Wallet w = new Wallet(USER, "Cash", WalletType.CASH, "INR", null);
        ReflectionTestUtils.setField(w, "id", 10L);
        w.setBalance(d("0.01"));
        when(walletRepo.lockAllByUser(eq(USER), anyCollection())).thenReturn(List.of(w));
        assertEquals("WALLET_NOT_EMPTY", assertThrows(BusinessRuleException.class, () -> service.archive(USER, 10L, "ip")).getCode());
    }

    @Test
    void emptyWalletCanBeArchived() {
        Wallet w = new Wallet(USER, "Cash", WalletType.CASH, "INR", null);
        ReflectionTestUtils.setField(w, "id", 10L);
        when(walletRepo.lockAllByUser(eq(USER), anyCollection())).thenReturn(List.of(w));
        assertEquals(true, service.archive(USER, 10L, "ip").archived());
    }

    @Test
    void anotherUsersWalletIsNotFound() {
        when(walletRepo.lockAllByUser(anyLong(), anyCollection())).thenReturn(List.of());
        assertThrows(com.finova.exception.ResourceNotFoundException.class, () -> service.archive(USER, 99L, "ip"));
    }

}
