package com.finova.debt.controller;

import com.finova.common.ApiResponse;
import com.finova.exception.BusinessRuleException;
import com.finova.exception.ResourceNotFoundException;
import com.finova.security.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Loans with monthly EMI, and subscriptions. These are records only: wallet balances do not change. */
@RestController
@RequestMapping("/api/v1")
public class DebtController {

    public record Debt(Long id, String direction, String name, BigDecimal principal, BigDecimal outstanding,
                       BigDecimal emi, String nextDue) {}
    public record NewDebt(@NotNull @Pattern(regexp = "BORROWED|LENT") String direction,
                          @NotBlank @Size(max = 120) String name,
                          @NotNull @DecimalMin("1") @Digits(integer = 12, fraction = 2) BigDecimal principal,
                          @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 4) BigDecimal rate,
                          @Min(1) @Max(360) int months,
                          @NotNull LocalDate startDate) {}
    public record Sub(Long id, String name, BigDecimal amount, String cycle, String nextDate) {}
    public record NewSub(@NotBlank @Size(max = 100) String name,
                         @NotNull @Positive @Digits(integer = 12, fraction = 2) BigDecimal amount,
                         @NotNull @Pattern(regexp = "WEEKLY|MONTHLY|YEARLY") String cycle,
                         @NotNull LocalDate nextDate) {}

    private final JdbcTemplate jdbc;

    public DebtController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/debts")
    public ApiResponse<List<Debt>> debts(@AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.ok(jdbc.query("""
                SELECT d.id, d.direction, d.counterparty_name, d.principal, d.outstanding_balance, d.emi_amount,
                  (SELECT MIN(due_date) FROM debt_installments WHERE debt_id = d.id AND status <> 'PAID')
                FROM debts d WHERE d.user_id = ? ORDER BY d.id
                """, (rs, n) -> new Debt(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getBigDecimal(4),
                rs.getBigDecimal(5), rs.getBigDecimal(6), rs.getString(7)), user.id()));
    }

    @PostMapping("/debts")
    @Transactional
    public ApiResponse<Boolean> addDebt(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody NewDebt d) {
        BigDecimal monthly = d.rate().divide(BigDecimal.valueOf(1200), MathContext.DECIMAL64);
        BigDecimal emi;
        if (monthly.signum() == 0) {
            emi = d.principal().divide(BigDecimal.valueOf(d.months()), 2, RoundingMode.HALF_UP);
        } else {
            BigDecimal growth = BigDecimal.ONE.add(monthly).pow(d.months(), MathContext.DECIMAL64);
            emi = d.principal().multiply(monthly).multiply(growth)
                    .divide(growth.subtract(BigDecimal.ONE), 2, RoundingMode.HALF_UP);
        }
        var keys = new GeneratedKeyHolder();
        BigDecimal first = emi;
        jdbc.update(connection -> {
            PreparedStatement s = connection.prepareStatement("INSERT INTO debts (user_id, direction, "
                    + "counterparty_name, principal, annual_rate_percent, start_date, tenure_months, emi_amount, "
                    + "outstanding_balance) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            Object[] values = {user.id(), d.direction(), d.name().trim(), d.principal(), d.rate(),
                    Date.valueOf(d.startDate()), d.months(), first, d.principal()};
            for (int i = 0; i < values.length; i++) s.setObject(i + 1, values[i]);
            return s;
        }, keys);
        long id = keys.getKey().longValue();
        BigDecimal left = d.principal();
        for (int no = 1; no <= d.months() && left.signum() > 0; no++) {
            BigDecimal interest = left.multiply(monthly).setScale(2, RoundingMode.HALF_UP);
            BigDecimal part = no == d.months() ? left : emi.subtract(interest).min(left);
            jdbc.update("INSERT INTO debt_installments (debt_id, installment_no, due_date, principal_component, "
                    + "interest_component, total_amount) VALUES (?, ?, ?, ?, ?, ?)",
                    id, no, Date.valueOf(d.startDate().plusMonths(no)), part, interest, part.add(interest));
            left = left.subtract(part);
        }
        return ApiResponse.ok(true);
    }

    @PostMapping("/debts/{id}/pay")
    @Transactional
    public ApiResponse<Boolean> pay(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id) {
        requireDebt(id, user.id());
        List<Map<String, Object>> next = jdbc.queryForList("SELECT id, principal_component, total_amount "
                + "FROM debt_installments WHERE debt_id = ? AND status <> 'PAID' ORDER BY installment_no "
                + "LIMIT 1 FOR UPDATE", id);
        if (next.isEmpty()) {
            throw new BusinessRuleException("ALREADY_PAID", "This loan is fully paid.");
        }
        Object installment = next.get(0).get("id");
        jdbc.update("UPDATE debt_installments SET status = 'PAID' WHERE id = ?", installment);
        jdbc.update("INSERT INTO debt_payments (debt_id, installment_id, amount, paid_on) VALUES (?, ?, ?, CURRENT_DATE)",
                id, installment, next.get(0).get("total_amount"));
        jdbc.update("UPDATE debts SET outstanding_balance = GREATEST(outstanding_balance - ?, 0) WHERE id = ?",
                next.get(0).get("principal_component"), id);
        jdbc.update("UPDATE debts SET status = 'COMPLETED' WHERE id = ? AND outstanding_balance = 0", id);
        return ApiResponse.ok(true);
    }

    @DeleteMapping("/debts/{id}")
    @Transactional
    public ApiResponse<Void> deleteDebt(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id) {
        requireDebt(id, user.id());
        jdbc.update("DELETE FROM debt_payments WHERE debt_id = ?", id);
        jdbc.update("DELETE FROM debt_installments WHERE debt_id = ?", id);
        jdbc.update("DELETE FROM debts WHERE id = ?", id);
        return ApiResponse.ok(null);
    }

    @GetMapping("/subscriptions")
    public ApiResponse<List<Sub>> subs(@AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.ok(jdbc.query("SELECT id, name, amount, billing_cycle, next_renewal_date "
                + "FROM subscriptions WHERE user_id = ? AND status = 'ACTIVE' ORDER BY next_renewal_date",
                (rs, n) -> new Sub(rs.getLong(1), rs.getString(2), rs.getBigDecimal(3), rs.getString(4),
                        rs.getString(5)), user.id()));
    }

    @PostMapping("/subscriptions")
    public ApiResponse<Boolean> addSub(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody NewSub s) {
        jdbc.update("INSERT INTO subscriptions (user_id, name, amount, billing_cycle, next_renewal_date) "
                + "VALUES (?, ?, ?, ?, ?)", user.id(), s.name().trim(), s.amount(), s.cycle(), Date.valueOf(s.nextDate()));
        return ApiResponse.ok(true);
    }

    @PostMapping("/subscriptions/{id}/renew")
    public ApiResponse<Boolean> renew(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id) {
        int changed = jdbc.update("UPDATE subscriptions SET next_renewal_date = CASE billing_cycle "
                + "WHEN 'WEEKLY' THEN DATE_ADD(next_renewal_date, INTERVAL 1 WEEK) "
                + "WHEN 'YEARLY' THEN DATE_ADD(next_renewal_date, INTERVAL 1 YEAR) "
                + "ELSE DATE_ADD(next_renewal_date, INTERVAL 1 MONTH) END "
                + "WHERE id = ? AND user_id = ? AND status = 'ACTIVE'", id, user.id());
        if (changed == 0) throw new ResourceNotFoundException("Subscription not found.");
        return ApiResponse.ok(true);
    }

    @DeleteMapping("/subscriptions/{id}")
    public ApiResponse<Void> cancel(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id) {
        int changed = jdbc.update("UPDATE subscriptions SET status = 'CANCELLED' WHERE id = ? AND user_id = ?",
                id, user.id());
        if (changed == 0) throw new ResourceNotFoundException("Subscription not found.");
        return ApiResponse.ok(null);
    }

    private void requireDebt(Long id, Long userId) {
        if (jdbc.queryForList("SELECT id FROM debts WHERE id = ? AND user_id = ? FOR UPDATE", id, userId).isEmpty()) {
            throw new ResourceNotFoundException("Loan not found.");
        }
    }
}
