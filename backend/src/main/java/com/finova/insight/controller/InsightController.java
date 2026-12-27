package com.finova.insight.controller;

import com.finova.budget.service.BudgetService;
import com.finova.common.ApiResponse;
import com.finova.security.AuthenticatedUser;
import com.finova.user.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Fixed rules over the user's own numbers. No AI. */
@RestController
@RequestMapping("/api/v1/insights")
public class InsightController {

    public record Insight(String level, String text) {}

    private final JdbcTemplate jdbc;
    private final BudgetService budgets;
    private final UserRepository users;
    private final Clock clock;

    public InsightController(JdbcTemplate jdbc, BudgetService budgets, UserRepository users, Clock clock) {
        this.jdbc = jdbc;
        this.budgets = budgets;
        this.users = users;
        this.clock = clock;
    }

    @GetMapping
    public ApiResponse<List<Insight>> list(@AuthenticationPrincipal AuthenticatedUser user) {
        ZoneId zone = ZoneId.of(users.findById(user.id()).orElseThrow().getTimezone());
        LocalDate today = LocalDate.now(clock.withZone(zone));
        LocalDate month = today.withDayOfMonth(1);
        BigDecimal income = total(user.id(), "INCOME", month, month.plusMonths(1), zone);
        BigDecimal spent = total(user.id(), "EXPENSE", month, month.plusMonths(1), zone);
        BigDecimal before = total(user.id(), "EXPENSE", month.minusMonths(1), month, zone);
        List<Insight> out = new ArrayList<>();

        for (var b : budgets.list(user.id())) {
            String name = b.categoryName() == null ? "All expenses" : b.categoryName();
            if (b.percent() >= 75) {
                out.add(new Insight("WARNING", name + " budget is " + b.percent() + "% used."));
            }
        }
        if (income.signum() > 0) {
            int rate = income.subtract(spent).multiply(BigDecimal.valueOf(100))
                    .divide(income, 0, RoundingMode.DOWN).intValue();
            out.add(rate >= 20
                    ? new Insight("GOOD", "You have kept " + rate + "% of this month's income.")
                    : new Insight("WARNING", "You have kept " + rate + "% of this month's income. Try for 20%."));
        } else if (spent.signum() > 0) {
            out.add(new Insight("INFO", "No income added this month. Add it to see your savings rate."));
        }
        if (before.signum() > 0 && spent.compareTo(before) > 0) {
            out.add(new Insight("WARNING", "This month's spending is already higher than last month's."));
        }
        jdbc.query("SELECT name, next_renewal_date FROM subscriptions WHERE user_id = ? AND status = 'ACTIVE' "
                        + "AND next_renewal_date <= ? ORDER BY next_renewal_date",
                rs -> {
                    out.add(new Insight("INFO", rs.getString(1) + " renewal date: " + rs.getString(2) + "."));
                }, user.id(), java.sql.Date.valueOf(today.plusDays(10)));
        jdbc.query("SELECT d.counterparty_name, i.due_date, i.total_amount FROM debt_installments i "
                        + "JOIN debts d ON d.id = i.debt_id WHERE d.user_id = ? AND d.direction = 'BORROWED' "
                        + "AND i.status <> 'PAID' AND i.due_date <= ? ORDER BY i.due_date LIMIT 5",
                rs -> {
                    out.add(new Insight("WARNING", "EMI for " + rs.getString(1) + " of "
                            + rs.getBigDecimal(3).setScale(2, RoundingMode.HALF_UP) + " is due on " + rs.getString(2) + "."));
                }, user.id(), java.sql.Date.valueOf(today.plusDays(10)));
        return ApiResponse.ok(out);
    }

    private BigDecimal total(Long userId, String type, LocalDate from, LocalDate to, ZoneId zone) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(amount), 0) FROM transactions WHERE user_id = ? "
                        + "AND type = ? AND deleted_at IS NULL AND occurred_at >= ? AND occurred_at < ?",
                BigDecimal.class, userId, type, utc(from, zone), utc(to, zone));
    }

    private static LocalDateTime utc(LocalDate date, ZoneId zone) {
        return LocalDateTime.ofInstant(date.atStartOfDay(zone).toInstant(), ZoneOffset.UTC);
    }
}
