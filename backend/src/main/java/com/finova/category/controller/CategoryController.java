package com.finova.category.controller;

import com.finova.category.dto.CategoryResponse;
import com.finova.category.entity.CategoryKind;
import com.finova.category.repository.CategoryRepository;
import com.finova.common.ApiResponse;
import com.finova.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Phase 6 lists the default categories. Creating custom categories arrives with budgets (Phase 7). */
@RestController
@RequestMapping("/api/v1/categories")
@Tag(name = "Categories")
public class CategoryController {

    private final CategoryRepository categories;

    public CategoryController(CategoryRepository categories) {
        this.categories = categories;
    }

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "Categories I can use (defaults + my own), optionally only INCOME or EXPENSE")
    public ApiResponse<List<CategoryResponse>> list(@AuthenticationPrincipal AuthenticatedUser user,
                                                    @RequestParam(required = false) CategoryKind kind) {
        return ApiResponse.ok(categories.findVisible(user.id()).stream()
                .filter(c -> kind == null || c.getKind() == kind)
                .map(CategoryResponse::from)
                .toList());
    }
}
