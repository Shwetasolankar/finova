package com.finova.transaction.controller;

import com.finova.auth.dto.ClientInfo;
import com.finova.common.ApiResponse;
import com.finova.common.PageResponse;
import com.finova.security.AuthenticatedUser;
import com.finova.transaction.dto.TransactionFilter;
import com.finova.transaction.dto.TransactionRequest;
import com.finova.transaction.dto.TransactionResponse;
import com.finova.transaction.entity.TransactionType;
import com.finova.transaction.service.TransactionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transactions")
@Tag(name = "Transactions")
public class TransactionController {

    private final TransactionService service;

    public TransactionController(TransactionService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Search, filter, sort and page my transactions (sort example: occurredAt,desc)")
    public ApiResponse<PageResponse<TransactionResponse>> list(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(required = false) TransactionType type,
            @RequestParam(required = false) Long walletId,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) BigDecimal maxAmount,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "occurredAt,desc") String sort) {
        TransactionFilter filter = new TransactionFilter(type, walletId, categoryId, from, to, minAmount, maxAmount, q);
        return ApiResponse.ok(service.list(user.id(), filter, page, size, sort));
    }

    @GetMapping("/{id}")
    public ApiResponse<TransactionResponse> get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id) {
        return ApiResponse.ok(service.get(user.id(), id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add income, an expense or a wallet-to-wallet transfer")
    public ApiResponse<TransactionResponse> create(@AuthenticationPrincipal AuthenticatedUser user,
                                                   @Valid @RequestBody TransactionRequest request, HttpServletRequest http) {
        return ApiResponse.ok(service.create(user.id(), request, ClientInfo.from(http).ipAddress()));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Edit a transaction (its type cannot change)")
    public ApiResponse<TransactionResponse> update(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id,
                                                   @Valid @RequestBody TransactionRequest request, HttpServletRequest http) {
        return ApiResponse.ok(service.update(user.id(), id, request, ClientInfo.from(http).ipAddress()));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a transaction (the money movement is reversed)")
    public ApiResponse<Void> delete(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id,
                                    HttpServletRequest http) {
        service.delete(user.id(), id, ClientInfo.from(http).ipAddress());
        return ApiResponse.ok(null);
    }
}
