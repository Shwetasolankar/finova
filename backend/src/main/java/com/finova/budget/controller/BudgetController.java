package com.finova.budget.controller;

import com.finova.budget.service.BudgetService;
import com.finova.common.ApiResponse;
import com.finova.security.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class BudgetController {

    public record NewBudget(Long categoryId,
                            @NotNull @Pattern(regexp = "WEEKLY|MONTHLY|YEARLY") String period,
                            @NotNull @Positive @Digits(integer = 15, fraction = 2) BigDecimal amount) {}

    public record NewCategory(@NotBlank @Size(max = 60) String name,
                              @NotNull @Pattern(regexp = "INCOME|EXPENSE") String kind) {}

    private final BudgetService service;

    public BudgetController(BudgetService service) {
        this.service = service;
    }

    @GetMapping("/budgets")
    public ApiResponse<List<BudgetService.Budget>> list(@AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.ok(service.list(user.id()));
    }

    @PostMapping("/budgets")
    public ApiResponse<List<BudgetService.Budget>> create(@AuthenticationPrincipal AuthenticatedUser user,
                                                          @Valid @RequestBody NewBudget body) {
        service.create(user.id(), body.categoryId(), body.period(), body.amount());
        return ApiResponse.ok(service.list(user.id()));
    }

    @DeleteMapping("/budgets/{id}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id) {
        service.delete(user.id(), id);
        return ApiResponse.ok(null);
    }

    @PostMapping("/categories")
    public ApiResponse<Boolean> createCategory(@AuthenticationPrincipal AuthenticatedUser user,
                                               @Valid @RequestBody NewCategory body) {
        service.createCategory(user.id(), body.name(), body.kind());
        return ApiResponse.ok(true);
    }
}
