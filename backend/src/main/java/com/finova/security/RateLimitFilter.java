package com.finova.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Slows down password guessing and email spam: limits calls to /api/v1/auth/** and the password-checking endpoints per
 * client IP address and path. (Behind a reverse proxy, configure the proxy to pass the real client IP.)
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private final FixedWindowRateLimiter limiter;

    public RateLimitFilter(FixedWindowRateLimiter limiter) {
        this.limiter = limiter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        boolean authEndpoint = path.startsWith("/api/v1/auth/") && !path.equals("/api/v1/auth/me");
        // These endpoints check the user's password, so they could be used to guess it.
        boolean passwordCheck = path.equals("/api/v1/users/me/password")
                || path.equals("/api/v1/users/me/deactivate") || path.equals("/api/v1/users/me/delete");
        return !(authEndpoint || passwordCheck);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String key = request.getRemoteAddr() + ":" + request.getRequestURI();
        if (!limiter.tryAcquire(key)) {
            response.setHeader("Retry-After", "60");
            JsonErrorWriter.write(response, 429, "RATE_LIMITED", "Too many attempts. Please wait a minute and try again.");
            return;
        }
        chain.doFilter(request, response);
    }
}
