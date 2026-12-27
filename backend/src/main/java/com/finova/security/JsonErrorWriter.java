package com.finova.security;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

/** Writes the standard error envelope from places that are outside Spring MVC (filters, entry points). */
public final class JsonErrorWriter {

    private JsonErrorWriter() {}

    /** code and message must be plain fixed text (no user input), so no JSON escaping is needed. */
    public static void write(HttpServletResponse response, int status, String code, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"success\":false,\"data\":null,\"error\":{\"code\":\"" + code
                + "\",\"message\":\"" + message + "\",\"details\":[]},\"timestamp\":\"" + Instant.now() + "\"}");
    }
}
