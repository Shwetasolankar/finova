package com.finova.goal.controller;

import com.finova.budget.service.BudgetService;
import com.finova.common.ApiResponse;
import com.finova.exception.BusinessRuleException;
import com.finova.exception.ResourceNotFoundException;
import com.finova.security.AuthenticatedUser;
import com.finova.user.repository.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.sql.Date;
import java.time.*;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Savings goals and the health score. Goal money is only tracked; wallet balances do not change. */
@RestController
@RequestMapping("/api/v1")
public class GoalController {

    public record Goal(Long id, String name, BigDecimal target, BigDecimal saved, String targetDate) {}
    public record NewGoal(@NotBlank @Size(max = 100) String name,
                          @NotNull @Positive @Digits(integer = 15, fraction = 2) BigDecimal target,
                          LocalDate targetDate) {}
    public record Money(@NotNull @Digits(integer = 15, fraction = 2) BigDecimal amount) {}
    public record Part(String name, int points, int max, String reason) {}
    public record Health(Integer score, List<Part> parts) {}

    private final JdbcTemplate jdbc;
    private final BudgetService budgets;
    private final UserRepository users;
    private final Clock clock;

    public GoalController(JdbcTemplate jdbc, BudgetService budgets, UserRepository users, Clock clock) {
        this.jdbc = jdbc;
        this.budgets = budgets;
        this.users = users;
        this.clock = clock;
    }

    @GetMapping("/goals")
    public ApiResponse<List<Goal>> list(@AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.ok(jdbc.query(
                "SELECT id, name, target_amount, current_amount, target_date FROM savings_goals "
                        + "WHERE user_id = ? AND status <> 'CANCELLED' ORDER BY id",
                (rs, n) -> new Goal(rs.getLong(1), rs.getString(2), rs.getBigDecimal(3), rs.getBigDecimal(4),
                        rs.getString(5)), user.id()));
    }

    @PostMapping("/goals")
    public ApiResponse<Boolean> create(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody NewGoal g) {
        jdbc.update("INSERT INTO savings_goals (user_id, name, target_amount, target_date) VALUES (?, ?, ?, ?)",
                user.id(), g.name().trim(), g.target(), g.targetDate() == null ? null : Date.valueOf(g.targetDate()));
        return ApiResponse.ok(true);
    }

    /** Positive amount adds money, negative takes it out. */
    @PostMapping("/goals/{id}/money")
    @Transactional
    public ApiResponse<Boolean> money(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id,
                                      @Valid @RequestBody Money body) {
        BigDecimal amount = body.amount();
        if (amount.signum() == 0) {
            throw new BusinessRuleException("ZERO_AMOUNT", "Enter an amount.");
        }
        int changed = jdbc.update("UPDATE savings_goals SET current_amount = current_amount + ? "
                + "WHERE id = ? AND user_id = ? AND current_amount + ? >= 0", amount, id, user.id(), amount);
        if (changed == 0) {
            throw new BusinessRuleException("GOAL_UPDATE_REFUSED", "Goal not found, or not enough saved in it.");
        }
        jdbc.update("INSERT INTO savings_contributions (goal_id, type, amount) VALUES (?, ?, ?)",
                id, amount.signum() > 0 ? "CONTRIBUTION" : "WITHDRAWAL", amount.abs());
        return ApiResponse.ok(true);
    }

    @DeleteMapping("/goals/{id}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id) {
        if (jdbc.update("DELETE FROM savings_goals WHERE id = ? AND user_id = ?", id, user.id()) == 0) {
            throw new ResourceNotFoundException("Goal not found.");
        }
        return ApiResponse.ok(null);
    }

    @GetMapping("/health-score")
    public ApiResponse<Health> health(@AuthenticationPrincipal AuthenticatedUser user) {
        ZoneId zone = ZoneId.of(users.findById(user.id()).orElseThrow().getTimezone());
        LocalDateTime from = LocalDateTime.ofInstant(
                LocalDate.now(clock.withZone(zone)).withDayOfMonth(1).atStartOfDay(zone).toInstant(), ZoneOffset.UTC);
        double income = sum("SELECT SUM(amount) FROM transactions WHERE user_id = ? AND type = 'INCOME' "
                + "AND deleted_at IS NULL AND occurred_at >= ?", user.id(), from);
        double expense = sum("SELECT SUM(amount) FROM transactions WHERE user_id = ? AND type = 'EXPENSE' "
                + "AND deleted_at IS NULL AND occurred_at >= ?", user.id(), from);
        double balance = sum("SELECT SUM(balance) FROM wallets WHERE user_id = ? AND archived = FALSE", user.id());

        List<Part> parts = new ArrayList<>();
        if (income > 0) {
            parts.add(part("Savings rate", (income - expense) / income / 0.20, 30,
                    "Full points when you save 20% of this month's income."));
        }
        var list = budgets.list(user.id());
        if (!list.isEmpty()) {
            long ok = list.stream().filter(b -> b.spent().compareTo(b.amount()) <= 0).count();
            parts.add(part("Budgets", (double) ok / list.size(), 25, ok + " of " + list.size() + " within limit."));
        }
        if (expense > 0) {
            parts.add(part("Emergency money", balance / (3 * expense), 20,
                    "Full points when balance covers 3 times this month's expenses."));
        }
        int max = parts.stream().mapToInt(Part::max).sum();
        Integer score = income <= 0 || max == 0 ? null : Math.round(100f * parts.stream().mapToInt(Part::points).sum() / max);
        return ApiResponse.ok(new Health(score, parts));
    }

    private static Part part(String name, double ratio, int max, String reason) {
        return new Part(name, (int) Math.round(max * Math.max(0, Math.min(1, ratio))), max, reason);
    }

    private double sum(String sql, Object... args) {
        BigDecimal v = jdbc.queryForObject(sql, BigDecimal.class, args);
        return v == null ? 0 : v.doubleValue();
    }
}
