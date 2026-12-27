package com.finova.user;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finova.exception.BusinessRuleException;
import com.finova.exception.GlobalExceptionHandler;
import com.finova.security.AuthenticatedUser;
import com.finova.security.JwtService;
import com.finova.security.SecurityConfig;
import com.finova.user.controller.UserController;
import com.finova.user.service.UserService;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(UserController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class UserControllerTest {

    @Autowired MockMvc mvc;
    @MockBean UserService userService;
    @MockBean JwtService jwtService;

    private static RequestPostProcessor loggedIn() {
        return authentication(new UsernamePasswordAuthenticationToken(
                new AuthenticatedUser(7L, "asha@example.com", Set.of("USER")), null,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))));
    }

    @Test
    void profileEndpointsRequireLogin() throws Exception {
        mvc.perform(get("/api/v1/users/me")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/users/me/delete").contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"x\"}"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void userIdComesFromTheTokenNotFromTheRequest() throws Exception {
        mvc.perform(post("/api/v1/users/me/deactivate").with(loggedIn()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"Secret123\"}"))
            .andExpect(status().isOk());
        verify(userService).deactivate(ArgumentMatchers.eq(7L), ArgumentMatchers.eq("Secret123"), ArgumentMatchers.any());
    }

    @Test
    void updateProfileRejectsInvalidCurrencyFormat() throws Exception {
        mvc.perform(patch("/api/v1/users/me").with(loggedIn()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"Asha\",\"timezone\":\"Asia/Kolkata\",\"currency\":\"RUPEES\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error.details[0].field").value("currency"));
    }

    @Test
    void changePasswordRejectsWeakNewPassword() throws Exception {
        mvc.perform(post("/api/v1/users/me/password").with(loggedIn()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"Secret123\",\"newPassword\":\"short\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error.details[0].field").value("newPassword"));
    }

    @Test
    void wrongPasswordIsA422NotA401() throws Exception {
        org.mockito.Mockito.doThrow(new BusinessRuleException("WRONG_PASSWORD", "The password you entered is incorrect."))
            .when(userService).deactivate(ArgumentMatchers.anyLong(), ArgumentMatchers.anyString(), ArgumentMatchers.any());
        mvc.perform(post("/api/v1/users/me/deactivate").with(loggedIn()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"bad\"}"))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.error.code").value("WRONG_PASSWORD"));
    }
}
