package com.finova.analytics.service;

import com.finova.analytics.dto.DashboardResponse;
import com.finova.analytics.dto.DashboardResponse.CategoryTotal;
import com.finova.analytics.dto.DashboardResponse.GoalProgress;
import com.finova.analytics.dto.DashboardResponse.MonthPoint;
import com.finova.analytics.dto.DashboardResponse.RecentTransaction;
import com.finova.analytics.dto.DashboardResponse.UpcomingPayment;
import com.finova.analytics.repository.DashboardRepository;
import com.finova.analytics.repository.DashboardRepository.DueRow;
import com.finova.analytics.repository.DashboardRepository.FlowRow;
import com.finova.exception.ResourceNotFoundException;
import com.finova.user.entity.User;
import com.finova.user.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds the dashboard from real database rows.
 *
 * Rules: income/expense never include TRANSFER; "this month" and the 6-month trend use the user's timezone
 * (a payment at 00:30 IST on the 1st belongs to the new month even though it is still the previous day in UTC);
 * savings rate = (income - expense) / income * 100 and is empty when there is no income.
 */
@Service
public class DashboardService {

    private static final int TREND_MONTHS = 6;
    private static final int UPCOMING_DAYS = 30;
    private static final int UPCOMING_LIMIT = 5;

    private final DashboardRepository repository;
    private final UserRepository users;
    private final Clock clock;

    public DashboardService(DashboardRepository repository, UserRepository users, Clock clock) {
        this.repository = repository;
        this.users = users;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public DashboardResponse getDashboard(long userId) {
        User user = users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found."));
        ZoneId zone = ZoneId.of(user.getTimezone());
        LocalDate today = LocalDate.now(clock.withZone(zone));
        YearMonth current = YearMonth.from(today);

        Instant trendStart = startOf(current.minusMonths(TREND_MONTHS - 1), zone);
        Instant monthStart = startOf(current, zone);
        Instant monthEnd = startOf(current.plusMonths(1), zone);

        // 1. monthly trend (and this month's totals) from one query, grouped in Java by the user's timezone
        Map<YearMonth, BigDecimal[]> months = new LinkedHashMap<>();
        for (int i = TREND_MONTHS - 1; i >= 0; i--) {
            months.put(current.minusMonths(i), new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
        }
        for (FlowRow row : repository.flows(userId, trendStart, monthEnd)) {
            BigDecimal[] bucket = months.get(YearMonth.from(row.occurredAt().atZone(zone)));
            if (bucket == null) {
                continue;
            }
            int slot = "INCOME".equals(row.type()) ? 0 : 1;
            bucket[slot] = bucket[slot].add(row.amount());
        }
        List<MonthPoint> trend = new ArrayList<>();
        months.forEach((ym, v) -> trend.add(new MonthPoint(ym.toString(), money(v[0]), money(v[1]))));

        BigDecimal income = months.get(current)[0];
        BigDecimal expense = months.get(current)[1];
        BigDecimal net = income.subtract(expense);
        BigDecimal savingsRate = income.signum() > 0
                ? net.multiply(BigDecimal.valueOf(100)).divide(income, 1, RoundingMode.HALF_EVEN) : null;

        // 2. top expense categories of this month
        List<CategoryTotal> categories = repository.topExpenseCategories(userId, monthStart, monthEnd).stream()
                .map(c -> new CategoryTotal(c.name(), c.color(), money(c.total()), percent(c.total(), expense)))
                .toList();

        // 3. recent transactions, goals, upcoming payments
        List<RecentTransaction> recent = repository.recentTransactions(userId).stream()
                .map(r -> new RecentTransaction(r.id(), r.type(), money(r.amount()), r.description(), r.merchant(),
                        r.categoryName(), r.walletName(), r.occurredAt()))
                .toList();
        List<GoalProgress> goals = repository.activeGoals(userId).stream()
                .map(g -> new GoalProgress(g.id(), g.name(), money(g.target()), money(g.current()),
                        goalPercent(g.current(), g.target()), g.targetDate()))
                .toList();

        return new DashboardResponse(user.getCurrency(), current.toString(), money(repository.totalBalance(userId)),
                money(income), money(expense), money(net), savingsRate, recent, categories, trend, goals,
                upcoming(userId, today));
    }

    private List<UpcomingPayment> upcoming(long userId, LocalDate today) {
        LocalDate until = today.plusDays(UPCOMING_DAYS);
        List<UpcomingPayment> all = new ArrayList<>();
        for (DueRow d : repository.dueSubscriptions(userId, until)) {
            all.add(new UpcomingPayment("SUBSCRIPTION", d.name(), money(d.amount()), d.dueDate(), d.dueDate().isBefore(today)));
        }
        for (DueRow d : repository.dueInstallments(userId, until)) {
            all.add(new UpcomingPayment("EMI", d.name(), money(d.amount()), d.dueDate(), d.dueDate().isBefore(today)));
        }
        all.sort(Comparator.comparing(UpcomingPayment::dueDate));
        return all.size() > UPCOMING_LIMIT ? all.subList(0, UPCOMING_LIMIT) : all;
    }

    private static Instant startOf(YearMonth month, ZoneId zone) {
        return month.atDay(1).atStartOfDay(zone).toInstant();
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_EVEN);
    }

    private static BigDecimal percent(BigDecimal part, BigDecimal whole) {
        if (whole.signum() <= 0) {
            return BigDecimal.ZERO.setScale(1);
        }
        return part.multiply(BigDecimal.valueOf(100)).divide(whole, 1, RoundingMode.HALF_EVEN);
    }

    /** Whole percent, capped at 100 for the progress bar. */
    private static int goalPercent(BigDecimal current, BigDecimal target) {
        if (target.signum() <= 0) {
            return 0;
        }
        BigDecimal p = current.multiply(BigDecimal.valueOf(100)).divide(target, 0, RoundingMode.DOWN);
        return Math.min(p.intValue(), 100);
    }
}
