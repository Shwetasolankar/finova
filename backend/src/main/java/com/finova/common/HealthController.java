package com.finova.common;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public liveness endpoint. It reports only that the API process is running. */
@RestController
@RequestMapping("/api/v1/health")
@Tag(name = "Health")
public class HealthController {

    public record HealthStatus(String status, String service, String version, Instant time) {}

    @GetMapping
    @Operation(summary = "API liveness check")
    public ApiResponse<HealthStatus> health() {
        return ApiResponse.ok(new HealthStatus("UP", "finova-api", "0.1.0", Instant.now()));
    }
}
