package com.finova.user.controller;

import com.finova.auth.dto.ClientInfo;
import com.finova.common.ApiResponse;
import com.finova.common.PageResponse;
import com.finova.security.AuthenticatedUser;
import com.finova.user.dto.ChangePasswordRequest;
import com.finova.user.dto.LoginActivityResponse;
import com.finova.user.dto.PasswordConfirmRequest;
import com.finova.user.dto.UpdateProfileRequest;
import com.finova.user.dto.UserResponse;
import com.finova.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Every method works only on the logged-in user (the id comes from the token, never from the URL). */
@RestController
@RequestMapping("/api/v1/users/me")
@Tag(name = "Profile")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    @Operation(summary = "My profile")
    public ApiResponse<UserResponse> me(@AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.ok(userService.get(user.id()));
    }

    @PatchMapping
    @Operation(summary = "Update name, timezone and currency")
    public ApiResponse<UserResponse> update(@AuthenticationPrincipal AuthenticatedUser user,
                                            @Valid @RequestBody UpdateProfileRequest request, HttpServletRequest http) {
        return ApiResponse.ok(userService.updateProfile(user.id(), request, ClientInfo.from(http)));
    }

    @PostMapping("/password")
    @Operation(summary = "Change password (ends all sessions)")
    public ApiResponse<Void> changePassword(@AuthenticationPrincipal AuthenticatedUser user,
                                            @Valid @RequestBody ChangePasswordRequest request, HttpServletRequest http) {
        userService.changePassword(user.id(), request, ClientInfo.from(http));
        return ApiResponse.ok(null);
    }

    @PostMapping("/deactivate")
    @Operation(summary = "Deactivate my account (needs password)")
    public ApiResponse<Void> deactivate(@AuthenticationPrincipal AuthenticatedUser user,
                                        @Valid @RequestBody PasswordConfirmRequest request, HttpServletRequest http) {
        userService.deactivate(user.id(), request.password(), ClientInfo.from(http));
        return ApiResponse.ok(null);
    }

    @PostMapping("/delete")
    @Operation(summary = "Permanently delete my account and data (needs password)")
    public ApiResponse<Void> delete(@AuthenticationPrincipal AuthenticatedUser user,
                                    @Valid @RequestBody PasswordConfirmRequest request, HttpServletRequest http) {
        userService.deleteAccount(user.id(), request.password(), ClientInfo.from(http));
        return ApiResponse.ok(null);
    }

    @GetMapping("/login-activity")
    @Operation(summary = "My recent login attempts, newest first")
    public ApiResponse<PageResponse<LoginActivityResponse>> loginActivity(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(userService.loginHistory(user.id(), page, size));
    }
}
