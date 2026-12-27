package com.finova.wallet.controller;

import com.finova.auth.dto.ClientInfo;
import com.finova.common.ApiResponse;
import com.finova.security.AuthenticatedUser;
import com.finova.wallet.dto.CreateWalletRequest;
import com.finova.wallet.dto.UpdateWalletRequest;
import com.finova.wallet.dto.WalletResponse;
import com.finova.wallet.service.WalletService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/wallets")
@Tag(name = "Wallets")
public class WalletController {

    private final WalletService walletService;

    public WalletController(WalletService walletService) {
        this.walletService = walletService;
    }

    @GetMapping
    @Operation(summary = "My wallets (archived ones only when includeArchived=true)")
    public ApiResponse<List<WalletResponse>> list(@AuthenticationPrincipal AuthenticatedUser user,
                                                  @RequestParam(defaultValue = "false") boolean includeArchived) {
        return ApiResponse.ok(walletService.list(user.id(), includeArchived));
    }

    @GetMapping("/{id}")
    public ApiResponse<WalletResponse> get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id) {
        return ApiResponse.ok(walletService.get(user.id(), id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a wallet (optionally with money already in it)")
    public ApiResponse<WalletResponse> create(@AuthenticationPrincipal AuthenticatedUser user,
                                              @Valid @RequestBody CreateWalletRequest request, HttpServletRequest http) {
        return ApiResponse.ok(walletService.create(user.id(), request, ClientInfo.from(http).ipAddress()));
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Rename a wallet / change a credit card limit")
    public ApiResponse<WalletResponse> update(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id,
                                              @Valid @RequestBody UpdateWalletRequest request, HttpServletRequest http) {
        return ApiResponse.ok(walletService.update(user.id(), id, request, ClientInfo.from(http).ipAddress()));
    }

    @PostMapping("/{id}/archive")
    @Operation(summary = "Archive an empty wallet")
    public ApiResponse<WalletResponse> archive(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id,
                                               HttpServletRequest http) {
        return ApiResponse.ok(walletService.archive(user.id(), id, ClientInfo.from(http).ipAddress()));
    }

    @PostMapping("/{id}/unarchive")
    public ApiResponse<WalletResponse> unarchive(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id,
                                                 HttpServletRequest http) {
        return ApiResponse.ok(walletService.unarchive(user.id(), id, ClientInfo.from(http).ipAddress()));
    }
}
