package com.finova.analytics.controller;

import com.finova.analytics.dto.DashboardResponse;
import com.finova.analytics.service.DashboardService;
import com.finova.common.ApiResponse;
import com.finova.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
@Tag(name = "Dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping
    @Operation(summary = "Dashboard numbers for the logged-in user (current month)")
    public ApiResponse<DashboardResponse> dashboard(@AuthenticationPrincipal AuthenticatedUser user) {
        return ApiResponse.ok(dashboardService.getDashboard(user.id()));
    }
}
