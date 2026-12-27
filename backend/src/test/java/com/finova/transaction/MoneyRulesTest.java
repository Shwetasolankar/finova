package com.finova.transaction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.finova.transaction.domain.BalanceRules;
import com.finova.transaction.domain.DateRanges;
import com.finova.transaction.domain.LedgerEffect;
import com.finova.transaction.domain.LedgerRules;
import com.finova.transaction.domain.LikeEscaper;
import com.finova.transaction.entity.EntryType;
import com.finova.transaction.entity.TransactionType;
import com.finova.wallet.entity.WalletType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The rules that protect the user's money. They need no Spring and no database. */
class MoneyRulesTest {

    private static BigDecimal d(String v) { return new BigDecimal(v); }

    // ---------------------------------------------------------------- ledger rules

    @Test
    void incomeIsOneCreditAndExpenseIsOneDebit() {
        List<LedgerEffect> in = LedgerRules.effectsOf(TransactionType.INCOME, 1L, null, d("500"));
        List<LedgerEffect> out = LedgerRules.effectsOf(TransactionType.EXPENSE, 1L, null, d("200"));
        assertEquals(List.of(new LedgerEffect(1L, EntryType.CREDIT, d("500"))), in);
        assertEquals(List.of(new LedgerEffect(1L, EntryType.DEBIT, d("200"))), out);
        assertEquals(0, d("500").compareTo(LedgerRules.netChange(in)));
        assertEquals(0, d("-200").compareTo(LedgerRules.netChange(out)));
    }

    @Test
    void transferIsBalancedAndNeverCreatesOrDestroysMoney() {
        List<LedgerEffect> t = LedgerRules.effectsOf(TransactionType.TRANSFER, 1L, 2L, d("123.45"));
        assertEquals(2, t.size());
        assertEquals(EntryType.DEBIT, t.get(0).entryType());
        assertEquals(1L, t.get(0).walletId());
        assertEquals(EntryType.CREDIT, t.get(1).entryType());
        assertEquals(2L, t.get(1).walletId());
        assertEquals(0, BigDecimal.ZERO.compareTo(LedgerRules.netChange(t)));   // exactly zero
    }

    @Test
    void transferNeedsTwoDifferentWallets() {
        assertThrows(IllegalArgumentException.class, () -> LedgerRules.effectsOf(TransactionType.TRANSFER, 1L, 1L, d("5")));
        assertThrows(IllegalArgumentException.class, () -> LedgerRules.effectsOf(TransactionType.TRANSFER, 1L, null, d("5")));
    }

    @Test
    void zeroAndNegativeAmountsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> LedgerRules.effectsOf(TransactionType.INCOME, 1L, null, d("0")));
        assertThrows(IllegalArgumentException.class, () -> LedgerRules.effectsOf(TransactionType.EXPENSE, 1L, null, d("-1")));
    }

    @Test
    void reversingAnythingRestoresTheOriginalBalance() {
        for (TransactionType type : List.of(TransactionType.INCOME, TransactionType.EXPENSE, TransactionType.TRANSFER)) {
            List<LedgerEffect> original = LedgerRules.effectsOf(type, 1L, type == TransactionType.TRANSFER ? 2L : null, d("77.77"));
            BigDecimal total = LedgerRules.netChange(original).add(LedgerRules.netChange(LedgerRules.reverse(original)));
            assertEquals(0, BigDecimal.ZERO.compareTo(total), type + " must cancel out");
        }
    }

    @Test
    void openingBalanceCreditsWhenPositiveAndDebitsWhenNegative() {
        assertEquals(new LedgerEffect(3L, EntryType.CREDIT, d("1000")), LedgerRules.openingEffect(3L, d("1000")));
        assertEquals(new LedgerEffect(3L, EntryType.DEBIT, d("250")), LedgerRules.openingEffect(3L, d("-250")));
        assertThrows(IllegalArgumentException.class, () -> LedgerRules.openingEffect(3L, d("0")));
    }

    @Test
    void decimalMoneyHasNoRoundingErrors() {
        // 0.1 + 0.2 is 0.30000000000000004 with double; with BigDecimal it is exactly 0.30
        BigDecimal sum = LedgerRules.netChange(List.of(
                new LedgerEffect(1L, EntryType.CREDIT, d("0.10")), new LedgerEffect(1L, EntryType.CREDIT, d("0.20"))));
        assertEquals(0, d("0.30").compareTo(sum));
    }

    // ---------------------------------------------------------------- balance rules

    @Test
    void normalWalletsCanNeverGoNegative() {
        for (WalletType type : List.of(WalletType.CASH, WalletType.BANK, WalletType.UPI, WalletType.CUSTOM)) {
            assertTrue(BalanceRules.violation(type, d("0"), null).isEmpty());
            assertEquals("INSUFFICIENT_BALANCE", BalanceRules.violation(type, d("-0.01"), null).orElseThrow());
        }
    }

    @Test
    void creditCardMayOweMoneyUpToItsLimit() {
        assertTrue(BalanceRules.violation(WalletType.CREDIT_CARD, d("-5000"), d("5000")).isEmpty());          // exactly at limit
        assertEquals("CREDIT_LIMIT_EXCEEDED",
                BalanceRules.violation(WalletType.CREDIT_CARD, d("-5000.01"), d("5000")).orElseThrow());
        assertTrue(BalanceRules.violation(WalletType.CREDIT_CARD, d("-999999"), null).isEmpty());             // no limit set
        assertTrue(BalanceRules.violation(WalletType.CREDIT_CARD, d("100"), d("5000")).isEmpty());            // overpaid
    }

    // ---------------------------------------------------------------- helpers

    @Test
    void searchTextWildcardsAreEscaped() {
        assertEquals("100\\% off", LikeEscaper.escape("100% off"));
        assertEquals("a\\_b", LikeEscaper.escape("a_b"));
        assertEquals("c:\\\\x", LikeEscaper.escape("c:\\x"));
        assertEquals("plain", LikeEscaper.escape("plain"));
    }

    @Test
    void dateRangeIsInclusiveOfTheLastDayInTheUsersTimezone() {
        ZoneId ist = ZoneId.of("Asia/Kolkata");
        // 1 Dec 00:00 IST = 30 Nov 18:30 UTC
        assertEquals(Instant.parse("2026-11-30T18:30:00Z"), DateRanges.startOfDay(LocalDate.of(2026, 12, 1), ist));
        // "to 31 Dec" must include 31 Dec 23:59 IST, so the exclusive end is 1 Jan 00:00 IST = 31 Dec 18:30 UTC
        Instant end = DateRanges.endExclusive(LocalDate.of(2026, 12, 31), ist);
        assertEquals(Instant.parse("2026-12-31T18:30:00Z"), end);
        assertFalse(Instant.parse("2026-12-31T18:29:59Z").isAfter(end));
    }
}
