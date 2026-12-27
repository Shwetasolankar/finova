package com.finova.analytics.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Everything the dashboard shows. All numbers are calculated from database rows of the logged-in user.
 * "Income" and "expense" exclude transfers between own wallets. Month boundaries use the user's timezone.
 * Amounts are assumed to be in the user's currency (multi-currency conversion is not supported yet).
 */
public record DashboardResponse(
        String currency,
        String month,                      // e.g. "2026-12"
        BigDecimal totalBalance,           // sum of all non-archived wallets
        BigDecimal totalIncome,            // this month
        BigDecimal totalExpense,           // this month
        BigDecimal netSavings,             // income - expense
        BigDecimal savingsRatePercent,     // net / income * 100, null when there is no income
        List<RecentTransaction> recentTransactions,
        List<CategoryTotal> topCategories,
        List<MonthPoint> monthlyTrend,     // last 6 months, oldest first
        List<GoalProgress> goals,
        List<UpcomingPayment> upcomingPayments) {

    public record RecentTransaction(long id, String type, BigDecimal amount, String description, String merchant,
                                    String categoryName, String walletName, Instant occurredAt) {}

    public record CategoryTotal(String name, String color, BigDecimal total, BigDecimal percentOfExpense) {}

    public record MonthPoint(String month, BigDecimal income, BigDecimal expense) {}

    public record GoalProgress(long id, String name, BigDecimal targetAmount, BigDecimal currentAmount,
                               int progressPercent, LocalDate targetDate) {}

    /** type is SUBSCRIPTION or EMI. */
    public record UpcomingPayment(String type, String name, BigDecimal amount, LocalDate dueDate, boolean overdue) {}
}
