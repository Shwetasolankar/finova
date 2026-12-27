package com.finova.analytics.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Read-only SQL for the dashboard. Timestamps are stored in UTC (DATETIME), so all time arguments are
 * UTC LocalDateTime values and are sent to MySQL unchanged. Every query is limited by user_id.
 */
@Repository
public class DashboardRepository {

    public record FlowRow(String type, BigDecimal amount, Instant occurredAt) {}
    public record RecentRow(long id, String type, BigDecimal amount, String description, String merchant,
                            String categoryName, String walletName, Instant occurredAt) {}
    public record CategoryRow(String name, String color, BigDecimal total) {}
    public record GoalRow(long id, String name, BigDecimal target, BigDecimal current, LocalDate targetDate) {}
    public record DueRow(String name, BigDecimal amount, LocalDate dueDate) {}

    static final String SQL_BALANCE = """
            SELECT COALESCE(SUM(balance), 0) FROM wallets WHERE user_id = ? AND archived = FALSE
            """;

    static final String SQL_FLOWS = """
            SELECT type, amount, occurred_at FROM transactions
            WHERE user_id = ? AND deleted_at IS NULL AND type IN ('INCOME', 'EXPENSE')
              AND occurred_at >= ? AND occurred_at < ?
            """;

    static final String SQL_RECENT = """
            SELECT t.id, t.type, t.amount, t.description, t.merchant, t.occurred_at,
                   c.name AS category_name, w.name AS wallet_name
            FROM transactions t
            JOIN wallets w ON w.id = t.wallet_id
            LEFT JOIN categories c ON c.id = t.category_id
            WHERE t.user_id = ? AND t.deleted_at IS NULL
            ORDER BY t.occurred_at DESC, t.id DESC
            LIMIT 5
            """;

    static final String SQL_TOP_CATEGORIES = """
            SELECT COALESCE(c.name, 'Uncategorized') AS name, COALESCE(c.color, '#94A3B8') AS color,
                   SUM(t.amount) AS total
            FROM transactions t
            LEFT JOIN categories c ON c.id = t.category_id
            WHERE t.user_id = ? AND t.deleted_at IS NULL AND t.type = 'EXPENSE'
              AND t.occurred_at >= ? AND t.occurred_at < ?
            GROUP BY c.id, c.name, c.color
            ORDER BY total DESC
            LIMIT 5
            """;

    static final String SQL_GOALS = """
            SELECT id, name, target_amount, current_amount, target_date FROM savings_goals
            WHERE user_id = ? AND status = 'ACTIVE'
            ORDER BY target_date IS NULL, target_date, id
            LIMIT 5
            """;

    static final String SQL_DUE_SUBSCRIPTIONS = """
            SELECT name, amount, next_renewal_date AS due_date FROM subscriptions
            WHERE user_id = ? AND status = 'ACTIVE' AND next_renewal_date <= ?
            ORDER BY next_renewal_date
            LIMIT 5
            """;

    // Only money the user still has to PAY (borrowed). Overdue installments are included.
    static final String SQL_DUE_INSTALLMENTS = """
            SELECT d.counterparty_name AS name, i.total_amount AS amount, i.due_date AS due_date
            FROM debt_installments i JOIN debts d ON d.id = i.debt_id
            WHERE d.user_id = ? AND d.direction = 'BORROWED' AND d.status = 'ACTIVE'
              AND i.status IN ('PENDING', 'OVERDUE') AND i.due_date <= ?
            ORDER BY i.due_date
            LIMIT 5
            """;

    private final JdbcTemplate jdbc;

    public DashboardRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static Instant instant(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        return rs.getObject(column, LocalDateTime.class).toInstant(ZoneOffset.UTC);
    }

    public BigDecimal totalBalance(long userId) {
        BigDecimal value = jdbc.queryForObject(SQL_BALANCE, BigDecimal.class, userId);
        return value == null ? BigDecimal.ZERO : value;
    }

    /** Income and expense rows between from (inclusive) and to (exclusive). */
    public List<FlowRow> flows(long userId, Instant from, Instant to) {
        return jdbc.query(SQL_FLOWS,
                (rs, i) -> new FlowRow(rs.getString("type"), rs.getBigDecimal("amount"), instant(rs, "occurred_at")),
                userId, utc(from), utc(to));
    }

    public List<RecentRow> recentTransactions(long userId) {
        return jdbc.query(SQL_RECENT, (rs, i) -> new RecentRow(rs.getLong("id"), rs.getString("type"),
                rs.getBigDecimal("amount"), rs.getString("description"), rs.getString("merchant"),
                rs.getString("category_name"), rs.getString("wallet_name"), instant(rs, "occurred_at")), userId);
    }

    public List<CategoryRow> topExpenseCategories(long userId, Instant from, Instant to) {
        return jdbc.query(SQL_TOP_CATEGORIES,
                (rs, i) -> new CategoryRow(rs.getString("name"), rs.getString("color"), rs.getBigDecimal("total")),
                userId, utc(from), utc(to));
    }

    public List<GoalRow> activeGoals(long userId) {
        return jdbc.query(SQL_GOALS, (rs, i) -> {
            java.sql.Date target = rs.getDate("target_date");
            return new GoalRow(rs.getLong("id"), rs.getString("name"), rs.getBigDecimal("target_amount"),
                    rs.getBigDecimal("current_amount"), target == null ? null : target.toLocalDate());
        }, userId);
    }

    public List<DueRow> dueSubscriptions(long userId, LocalDate until) {
        return jdbc.query(SQL_DUE_SUBSCRIPTIONS, (rs, i) -> new DueRow(rs.getString("name"),
                rs.getBigDecimal("amount"), rs.getDate("due_date").toLocalDate()), userId, until);
    }

    public List<DueRow> dueInstallments(long userId, LocalDate until) {
        return jdbc.query(SQL_DUE_INSTALLMENTS, (rs, i) -> new DueRow(rs.getString("name"),
                rs.getBigDecimal("amount"), rs.getDate("due_date").toLocalDate()), userId, until);
    }
}
