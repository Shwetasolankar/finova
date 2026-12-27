package com.finova.transaction;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finova.common.PageResponse;
import com.finova.exception.BusinessRuleException;
import com.finova.exception.GlobalExceptionHandler;
import com.finova.security.AuthenticatedUser;
import com.finova.security.JwtService;
import com.finova.security.SecurityConfig;
import com.finova.transaction.controller.TransactionController;
import com.finova.transaction.service.TransactionService;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(TransactionController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class TransactionControllerTest {

    @Autowired MockMvc mvc;
    @MockBean TransactionService service;
    @MockBean JwtService jwtService;

    private static RequestPostProcessor loggedIn() {
        return authentication(new UsernamePasswordAuthenticationToken(
                new AuthenticatedUser(7L, "a@x.com", Set.of("USER")), null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
    }

    private static String body(String amount) {
        return "{\"type\":\"EXPENSE\",\"walletId\":1,\"amount\":" + amount + ",\"occurredAt\":\"2026-12-10T07:00:00Z\"}";
    }

    @Test
    void requiresLogin() throws Exception {
        mvc.perform(get("/api/v1/transactions")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/transactions").contentType(MediaType.APPLICATION_JSON).content(body("10")))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void zeroAndNegativeAmountsAreRejected() throws Exception {
        for (String amount : List.of("0", "-5", "0.001")) {
            mvc.perform(post("/api/v1/transactions").with(loggedIn()).contentType(MediaType.APPLICATION_JSON).content(body(amount)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details[0].field").value("amount"));
        }
    }

    @Test
    void moreThanTwoDecimalPlacesIsRejected() throws Exception {
        mvc.perform(post("/api/v1/transactions").with(loggedIn()).contentType(MediaType.APPLICATION_JSON).content(body("10.123")))
            .andExpect(status().isBadRequest());
    }

    @Test
    void invalidDateFormatIsRejected() throws Exception {
        mvc.perform(post("/api/v1/transactions").with(loggedIn()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"EXPENSE\",\"walletId\":1,\"amount\":10,\"occurredAt\":\"not-a-date\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void userIdComesFromTheToken() throws Exception {
        mvc.perform(post("/api/v1/transactions").with(loggedIn()).contentType(MediaType.APPLICATION_JSON).content(body("10")))
            .andExpect(status().isCreated());
        verify(service).create(eq(7L), any(), anyString());
    }

    @Test
    void businessRuleErrorsAre422() throws Exception {
        when(service.create(any(), any(), any())).thenThrow(new BusinessRuleException("INSUFFICIENT_BALANCE", "Not enough balance in \"Cash\"."));
        mvc.perform(post("/api/v1/transactions").with(loggedIn()).contentType(MediaType.APPLICATION_JSON).content(body("10")))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.error.code").value("INSUFFICIENT_BALANCE"));
    }

    @Test
    void invalidFilterValueIsA400NotA500() throws Exception {
        mvc.perform(get("/api/v1/transactions?type=BANANA").with(loggedIn()))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error.code").value("INVALID_PARAMETER"));
        mvc.perform(get("/api/v1/transactions?from=31-12-2026").with(loggedIn())).andExpect(status().isBadRequest());
    }

    @Test
    void listPassesFiltersAndPaging() throws Exception {
        when(service.list(any(), any(), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt(), anyString()))
            .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));
        mvc.perform(get("/api/v1/transactions?type=EXPENSE&walletId=1&q=lunch&from=2026-12-01&to=2026-12-31&page=0&size=20&sort=amount,asc")
                .with(loggedIn()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(0));
    }
}
