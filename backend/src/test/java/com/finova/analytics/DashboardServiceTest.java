package com.finova.analytics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.finova.analytics.dto.DashboardResponse;
import com.finova.analytics.repository.DashboardRepository;
import com.finova.analytics.repository.DashboardRepository.CategoryRow;
import com.finova.analytics.repository.DashboardRepository.DueRow;
import com.finova.analytics.repository.DashboardRepository.FlowRow;
import com.finova.analytics.repository.DashboardRepository.GoalRow;
import com.finova.analytics.service.DashboardService;
import com.finova.user.entity.User;
import com.finova.user.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DashboardServiceTest {

    // "Now" = 15 Dec 2026, 07:00 UTC (12:30 in India)
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-15T07:00:00Z"), ZoneOffset.UTC);

    private DashboardRepository repo;
    private UserRepository users;
    private User user;
    private DashboardService service;

    private static BigDecimal d(String v) { return new BigDecimal(v); }

    @BeforeEach
    void setUp() {
        repo = mock(DashboardRepository.class);
        users = mock(UserRepository.class);
        user = new User();
        user.setTimezone("Asia/Kolkata");
        user.setCurrency("INR");
        when(users.findById(1L)).thenReturn(Optional.of(user));
        when(repo.totalBalance(anyLong())).thenReturn(d("6000.5000"));
        when(repo.flows(anyLong(), any(), any())).thenReturn(List.of());
        when(repo.recentTransactions(anyLong())).thenReturn(List.of());
        when(repo.topExpenseCategories(anyLong(), any(), any())).thenReturn(List.of());
        when(repo.activeGoals(anyLong())).thenReturn(List.of());
        when(repo.dueSubscriptions(anyLong(), any())).thenReturn(List.of());
        when(repo.dueInstallments(anyLong(), any())).thenReturn(List.of());
        service = new DashboardService(repo, users, CLOCK);
    }

    @Test
    void emptyAccountGivesZerosAndSixMonthsOfTrend() {
        DashboardResponse r = service.getDashboard(1L);
        assertEquals("2026-12", r.month());
        assertEquals(0, r.totalIncome().compareTo(BigDecimal.ZERO));
        assertEquals(6, r.monthlyTrend().size());
        assertEquals("2026-07", r.monthlyTrend().get(0).month());
        assertEquals("2026-12", r.monthlyTrend().get(5).month());
        assertNull(r.savingsRatePercent());              // no income -> no rate (never divide by zero)
        assertTrue(r.recentTransactions().isEmpty());
    }

    @Test
    void totalsAndSavingsRateComeFromThisMonthOnly() {
        when(repo.flows(anyLong(), any(), any())).thenReturn(List.of(
                new FlowRow("INCOME", d("50000"), Instant.parse("2026-12-02T05:00:00Z")),
                new FlowRow("EXPENSE", d("1200.25"), Instant.parse("2026-12-10T07:00:00Z")),
                new FlowRow("EXPENSE", d("300"), Instant.parse("2026-12-11T07:00:00Z")),
                new FlowRow("EXPENSE", d("800"), Instant.parse("2026-11-20T07:00:00Z"))));   // last month
        DashboardResponse r = service.getDashboard(1L);

        assertEquals(d("50000.00"), r.totalIncome());
        assertEquals(d("1500.25"), r.totalExpense());
        assertEquals(d("48499.75"), r.netSavings());
        assertEquals(d("97.0"), r.savingsRatePercent());     // 48499.75 / 50000 * 100 = 96.9995 -> 97.0
        assertEquals(d("800.00"), r.monthlyTrend().get(4).expense());   // November bucket
        assertEquals(d("6000.50"), r.totalBalance());
    }

    @Test
    void monthBoundaryUsesTheUsersTimezone() {
        // 2026-11-30 19:00 UTC is 1 Dec 00:30 in India -> December. In UTC it would wrongly be November.
        when(repo.flows(anyLong(), any(), any())).thenReturn(List.of(
                new FlowRow("INCOME", d("1000"), Instant.parse("2026-11-30T19:00:00Z"))));
        DashboardResponse r = service.getDashboard(1L);
        assertEquals(d("1000.00"), r.totalIncome());
        assertEquals(d("0.00"), r.monthlyTrend().get(4).income());
    }

    @Test
    void categoryPercentagesAreShareOfMonthlyExpense() {
        when(repo.flows(anyLong(), any(), any())).thenReturn(List.of(
                new FlowRow("EXPENSE", d("1500"), Instant.parse("2026-12-10T07:00:00Z"))));
        when(repo.topExpenseCategories(anyLong(), any(), any())).thenReturn(List.of(
                new CategoryRow("Food", "#F97316", d("1200")), new CategoryRow("Bus", "#3B82F6", d("300"))));
        DashboardResponse r = service.getDashboard(1L);
        assertEquals(d("80.0"), r.topCategories().get(0).percentOfExpense());
        assertEquals(d("20.0"), r.topCategories().get(1).percentOfExpense());
    }

    @Test
    void goalProgressIsCappedAt100AndHandlesZeroTarget() {
        when(repo.activeGoals(anyLong())).thenReturn(List.of(
                new GoalRow(1, "Trip", d("1000"), d("250"), null),
                new GoalRow(2, "Over", d("100"), d("150"), null),
                new GoalRow(3, "Zero", d("0"), d("0"), null)));
        DashboardResponse r = service.getDashboard(1L);
        assertEquals(25, r.goals().get(0).progressPercent());
        assertEquals(100, r.goals().get(1).progressPercent());
        assertEquals(0, r.goals().get(2).progressPercent());
    }

    @Test
    void upcomingPaymentsMergeSortedAndMarkOverdue() {
        when(repo.dueSubscriptions(anyLong(), any())).thenReturn(List.of(new DueRow("Netflix", d("649"), LocalDate.of(2026, 12, 20))));
        when(repo.dueInstallments(anyLong(), any())).thenReturn(List.of(new DueRow("Bank loan", d("9000"), LocalDate.of(2026, 12, 10))));
        DashboardResponse r = service.getDashboard(1L);
        assertEquals("EMI", r.upcomingPayments().get(0).type());
        assertTrue(r.upcomingPayments().get(0).overdue());
        assertEquals("SUBSCRIPTION", r.upcomingPayments().get(1).type());
        assertEquals(false, r.upcomingPayments().get(1).overdue());
    }
}
