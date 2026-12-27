package com.finova.auth.dto;

import jakarta.servlet.http.HttpServletRequest;

/** Who is calling (for login history and refresh-token records). */
public record ClientInfo(String ipAddress, String userAgent) {

    public static ClientInfo from(HttpServletRequest request) {
        String ua = request.getHeader("User-Agent");
        if (ua != null && ua.length() > 255) {
            ua = ua.substring(0, 255);
        }
        return new ClientInfo(request.getRemoteAddr(), ua);
    }
}
