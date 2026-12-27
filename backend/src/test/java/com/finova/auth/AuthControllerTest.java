package com.finova.auth;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finova.auth.controller.AuthController;
import com.finova.auth.service.AuthService;
import com.finova.exception.AuthenticationFailedException;
import com.finova.exception.GlobalExceptionHandler;
import com.finova.security.AuthenticatedUser;
import com.finova.security.JwtService;
import com.finova.security.SecurityConfig;
import com.finova.user.dto.UserResponse;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class AuthControllerTest {

    @Autowired MockMvc mvc;
    @MockBean AuthService authService;
    @MockBean JwtService jwtService;

    private static final String VALID_REGISTER =
            "{\"fullName\":\"Asha\",\"email\":\"asha@example.com\",\"password\":\"Secret123\"}";

    @Test
    void registerReturns201WithUserAndNoPassword() throws Exception {
        when(authService.register(any())).thenReturn(new UserResponse(1L, "asha@example.com", "Asha", "Asia/Kolkata",
                "INR", "ACTIVE", false, Set.of("USER"), Instant.now()));
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(VALID_REGISTER))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.email").value("asha@example.com"))
            .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
            .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test
    void registerWithWeakPasswordReturns400WithFieldDetails() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"Asha\",\"email\":\"asha@example.com\",\"password\":\"short\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.error.details[0].field").value("password"));
    }

    @Test
    void registerWithInvalidEmailReturns400() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"Asha\",\"email\":\"not-an-email\",\"password\":\"Secret123\"}"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void malformedJsonReturns400() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{oops"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void wrongLoginReturns401WithEnvelope() throws Exception {
        when(authService.login(any(), any())).thenThrow(new AuthenticationFailedException("Invalid email or password."));
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"asha@example.com\",\"password\":\"x\"}"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.success").value(false))
            .andExpect(jsonPath("$.error.message").value("Invalid email or password."));
    }

    @Test
    void meWithoutTokenReturns401() throws Exception {
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void meWithLoggedInUserReturnsProfile() throws Exception {
        AuthenticatedUser principal = new AuthenticatedUser(1L, "asha@example.com", Set.of("USER"));
        when(authService.currentUser(1L)).thenReturn(new UserResponse(1L, "asha@example.com", "Asha", "Asia/Kolkata",
                "INR", "ACTIVE", true, Set.of("USER"), Instant.now()));
        mvc.perform(get("/api/v1/auth/me").with(authentication(new UsernamePasswordAuthenticationToken(
                    principal, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.fullName").value("Asha"));
    }

    @Test
    void adminAreaIsForbiddenForNormalUsers() throws Exception {
        AuthenticatedUser principal = new AuthenticatedUser(1L, "asha@example.com", Set.of("USER"));
        mvc.perform(get("/api/v1/admin/users").with(authentication(new UsernamePasswordAuthenticationToken(
                    principal, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))))))
            .andExpect(status().isForbidden());
    }
}
