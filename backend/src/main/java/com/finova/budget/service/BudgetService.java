package com.finova.budget.service;

import com.finova.budget.domain.BudgetPeriods;
import com.finova.exception.BusinessRuleException;
import com.finova.exception.ResourceNotFoundException;
import com.finova.user.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BudgetService {

    public record Budget(Long id, Long categoryId, String categoryName, String period,
                         BigDecimal amount, BigDecimal spent, int percent) {}

    private final JdbcTemplate jdbc;
    private final UserRepository users;
    private final Clock clock;

    public BudgetService(JdbcTemplate jdbc, UserRepository users, Clock clock) {
        this.jdbc = jdbc;
        this.users = users;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Budget> list(Long userId) {
        ZoneId zone = ZoneId.of(users.findById(userId).orElseThrow().getTimezone());
        LocalDate today = LocalDate.now(clock.withZone(zone));
        return jdbc.query("""
                SELECT b.id, b.category_id, c.name, b.period, b.amount FROM budgets b
                LEFT JOIN categories c ON c.id = b.category_id
                WHERE b.user_id = ? AND b.active = TRUE ORDER BY b.id
                """, (rs, n) -> {
            String period = rs.getString("period");
            Long categoryId = rs.getObject("category_id", Long.class);
            BigDecimal amount = rs.getBigDecimal("amount");
            LocalDate start = BudgetPeriods.start(period, today);
            BigDecimal spent = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(amount), 0) FROM transactions
                    WHERE user_id = ? AND type = 'EXPENSE' AND deleted_at IS NULL
                      AND occurred_at >= ? AND occurred_at < ?
                      AND (? IS NULL OR category_id = ?)
                    """, BigDecimal.class, userId, utc(start, zone),
                    utc(BudgetPeriods.end(period, start), zone), categoryId, categoryId);
            int percent = spent.multiply(BigDecimal.valueOf(100)).divide(amount, 0, RoundingMode.DOWN).intValue();
            return new Budget(rs.getLong("id"), categoryId, rs.getString("name"), period, amount, spent, percent);
        }, userId);
    }

    @Transactional
    public void create(Long userId, Long categoryId, String period, BigDecimal amount) {
        if (categoryId != null && count("""
                SELECT COUNT(*) FROM categories WHERE id = ? AND kind = 'EXPENSE' AND archived = FALSE
                AND (user_id IS NULL OR user_id = ?)""", categoryId, userId) == 0) {
            throw new ResourceNotFoundException("Expense category not found.");
        }
        if (count("SELECT COUNT(*) FROM budgets WHERE user_id = ? AND active = TRUE AND period = ? AND category_id <=> ?",
                userId, period, categoryId) > 0) {
            throw new BusinessRuleException("BUDGET_EXISTS", "A budget for this category and period already exists.");
        }
        jdbc.update("INSERT INTO budgets (user_id, category_id, period, amount, start_date) VALUES (?, ?, ?, ?, ?)",
                userId, categoryId, period, amount, LocalDate.now(clock));
    }

    @Transactional
    public void delete(Long userId, Long id) {
        if (jdbc.update("DELETE FROM budgets WHERE id = ? AND user_id = ?", id, userId) == 0) {
            throw new ResourceNotFoundException("Budget not found.");
        }
    }

    @Transactional
    public void createCategory(Long userId, String name, String kind) {
        if (count("SELECT COUNT(*) FROM categories WHERE (user_id IS NULL OR user_id = ?) AND kind = ? AND name = ?",
                userId, kind, name.trim()) > 0) {
            throw new BusinessRuleException("CATEGORY_EXISTS", "That category already exists.");
        }
        jdbc.update("INSERT INTO categories (user_id, name, kind) VALUES (?, ?, ?)", userId, name.trim(), kind);
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private static LocalDateTime utc(LocalDate date, ZoneId zone) {
        return LocalDateTime.ofInstant(date.atStartOfDay(zone).toInstant(), ZoneOffset.UTC);
    }
}
