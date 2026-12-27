package com.finova.shared.controller;

import com.finova.common.ApiResponse;
import com.finova.exception.BusinessRuleException;
import com.finova.exception.ResourceNotFoundException;
import com.finova.security.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/groups")
public class GroupController {

    public record Group(Long id, String name) {}
    public record Member(Long id, String name, BigDecimal balance) {}
    public record Expense(String description, BigDecimal amount, String paidBy, String date) {}
    public record Payment(Long fromId, String from, Long toId, String to, BigDecimal amount) {}
    public record Detail(List<Member> members, List<Expense> expenses, List<Payment> suggestions, Long me) {}
    public record NewGroup(@NotBlank @Size(max = 100) String name) {}
    public record NewMember(@NotBlank @Email String email) {}
    public record NewExpense(@NotBlank @Size(max = 255) String description,
                             @NotNull @Positive @Digits(integer = 15, fraction = 2) BigDecimal amount) {}
    public record Settle(@NotNull Long fromId, @NotNull Long toId,
                         @NotNull @Positive @Digits(integer = 15, fraction = 2) BigDecimal amount) {}

    private final JdbcTemplate jdbc;

    public GroupController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public ApiResponse<List<Group>> list(@AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.ok(jdbc.query("SELECT g.id, g.name FROM finance_groups g "
                + "JOIN group_members m ON m.group_id = g.id WHERE m.user_id = ? ORDER BY g.id",
                (rs, n) -> new Group(rs.getLong(1), rs.getString(2)), user.id()));
    }

    @PostMapping
    @Transactional
    public ApiResponse<Boolean> create(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody NewGroup body) {
        long id = insert("INSERT INTO finance_groups (name, created_by) VALUES (?, ?)", body.name().trim(), user.id());
        jdbc.update("INSERT INTO group_members (group_id, user_id, role) VALUES (?, ?, 'OWNER')", id, user.id());
        return ApiResponse.ok(true);
    }

    @GetMapping("/{id}")
    public ApiResponse<Detail> detail(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id) {
        requireMember(id, user.id());
        List<Member> members = members(id);
        List<Expense> expenses = jdbc.query("SELECT e.description, e.amount, u.full_name, e.expense_date "
                + "FROM shared_expenses e JOIN users u ON u.id = e.paid_by WHERE e.group_id = ? ORDER BY e.id DESC",
                (rs, n) -> new Expense(rs.getString(1), rs.getBigDecimal(2), rs.getString(3), rs.getString(4)), id);
        return ApiResponse.ok(new Detail(members, expenses, suggest(members), user.id()));
    }

    @PostMapping("/{id}/members")
    public ApiResponse<Boolean> addMember(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id,
                                          @Valid @RequestBody NewMember body) {
        requireMember(id, user.id());
        List<Long> found = jdbc.queryForList("SELECT id FROM users WHERE email = ?", Long.class, body.email().trim());
        if (found.isEmpty()) {
            throw new BusinessRuleException("NO_SUCH_USER", "This email has no Finova account yet. Ask them to register.");
        }
        if (isMember(id, found.get(0))) {
            throw new BusinessRuleException("ALREADY_MEMBER", "Already in this group.");
        }
        jdbc.update("INSERT INTO group_members (group_id, user_id) VALUES (?, ?)", id, found.get(0));
        return ApiResponse.ok(true);
    }

    /** The signed-in user paid; the amount is split equally between all members. */
    @PostMapping("/{id}/expenses")
    @Transactional
    public ApiResponse<Boolean> addExpense(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id,
                                           @Valid @RequestBody NewExpense body) {
        requireMember(id, user.id());
        List<Long> ids = jdbc.queryForList("SELECT user_id FROM group_members WHERE group_id = ? ORDER BY id",
                Long.class, id);
        long expenseId = insert("INSERT INTO shared_expenses (group_id, paid_by, amount, description, split_type, "
                + "expense_date, created_by) VALUES (?, ?, ?, ?, 'EQUAL', CURRENT_DATE, ?)",
                id, user.id(), body.amount(), body.description().trim(), user.id());
        BigDecimal share = body.amount().divide(BigDecimal.valueOf(ids.size()), 2, RoundingMode.DOWN);
        BigDecimal extra = body.amount().subtract(share.multiply(BigDecimal.valueOf(ids.size())));
        for (Long memberId : ids) {
            BigDecimal paisa = extra.signum() > 0 ? new BigDecimal("0.01") : BigDecimal.ZERO;
            extra = extra.subtract(paisa);
            jdbc.update("INSERT INTO expense_splits (shared_expense_id, user_id, amount) VALUES (?, ?, ?)",
                    expenseId, memberId, share.add(paisa));
        }
        return ApiResponse.ok(true);
    }

    @PostMapping("/{id}/settlements")
    public ApiResponse<Boolean> settle(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id,
                                       @Valid @RequestBody Settle s) {
        requireMember(id, user.id());
        boolean mine = s.fromId().equals(user.id()) || s.toId().equals(user.id());
        if (!mine || s.fromId().equals(s.toId()) || !isMember(id, s.fromId()) || !isMember(id, s.toId())) {
            throw new BusinessRuleException("BAD_SETTLEMENT", "You can only record your own payments in this group.");
        }
        jdbc.update("INSERT INTO settlements (group_id, from_user_id, to_user_id, amount, settled_on) "
                + "VALUES (?, ?, ?, ?, CURRENT_DATE)", id, s.fromId(), s.toId(), s.amount());
        return ApiResponse.ok(true);
    }

    /** Positive balance: others owe this member. Negative: this member owes. */
    private List<Member> members(Long groupId) {
        return jdbc.query("""
                SELECT u.id, u.full_name,
                  COALESCE((SELECT SUM(amount) FROM shared_expenses WHERE group_id = m.group_id AND paid_by = u.id), 0)
                - COALESCE((SELECT SUM(s.amount) FROM expense_splits s JOIN shared_expenses e ON e.id = s.shared_expense_id
                            WHERE e.group_id = m.group_id AND s.user_id = u.id), 0)
                + COALESCE((SELECT SUM(amount) FROM settlements WHERE group_id = m.group_id AND from_user_id = u.id), 0)
                - COALESCE((SELECT SUM(amount) FROM settlements WHERE group_id = m.group_id AND to_user_id = u.id), 0)
                FROM group_members m JOIN users u ON u.id = m.user_id WHERE m.group_id = ? ORDER BY m.id
                """, (rs, n) -> new Member(rs.getLong(1), rs.getString(2), rs.getBigDecimal(3)), groupId);
    }

    static List<Payment> suggest(List<Member> members) {
        BigDecimal[] left = members.stream().map(Member::balance).toArray(BigDecimal[]::new);
        List<Payment> out = new ArrayList<>();
        while (left.length > 1) {
            int low = 0;
            int high = 0;
            for (int i = 1; i < left.length; i++) {
                if (left[i].compareTo(left[low]) < 0) low = i;
                if (left[i].compareTo(left[high]) > 0) high = i;
            }
            BigDecimal pay = left[low].negate().min(left[high]);
            if (pay.compareTo(new BigDecimal("0.01")) < 0) break;
            Member from = members.get(low);
            Member to = members.get(high);
            out.add(new Payment(from.id(), from.name(), to.id(), to.name(), pay));
            left[low] = left[low].add(pay);
            left[high] = left[high].subtract(pay);
        }
        return out;
    }

    private boolean isMember(Long groupId, Long userId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM group_members WHERE group_id = ? AND user_id = ?",
                Integer.class, groupId, userId) > 0;
    }

    private void requireMember(Long groupId, Long userId) {
        if (!isMember(groupId, userId)) {
            throw new ResourceNotFoundException("Group not found.");
        }
    }

    private long insert(String sql, Object... args) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) statement.setObject(i + 1, args[i]);
            return statement;
        }, keys);
        return keys.getKey().longValue();
    }
}
