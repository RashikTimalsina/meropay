package com.rashiktimalsina.meropay.common.exception;

import com.rashiktimalsina.meropay.admin.controller.AdminController;
import com.rashiktimalsina.meropay.admin.service.AdminService;
import com.rashiktimalsina.meropay.khalti.controller.KhaltiController;
import com.rashiktimalsina.meropay.khalti.service.KhaltiService;
import com.rashiktimalsina.meropay.transaction.controller.TransactionController;
import com.rashiktimalsina.meropay.transaction.entity.Transaction;
import com.rashiktimalsina.meropay.transaction.service.TransactionService;
import com.rashiktimalsina.meropay.user.controller.AuthController;
import com.rashiktimalsina.meropay.user.service.AuthService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.util.TypeInformation;
import org.springframework.data.mapping.PropertyReferenceException;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Bug #9: mistakes made by the client must return 4xx, not 500.
class ClientErrorResponsesTest {

    private final AuthService authService = mock(AuthService.class);
    private final TransactionService transactionService = mock(TransactionService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders
                .standaloneSetup(
                        new AuthController(authService),
                        new AdminController(mock(AdminService.class)),
                        new KhaltiController(mock(KhaltiService.class)),
                        new TransactionController(transactionService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(
                        new AuthenticationPrincipalArgumentResolver(),
                        new PageableHandlerMethodArgumentResolver())
                .build();
        UsernamePasswordAuthenticationToken auth = UsernamePasswordAuthenticationToken.authenticated(
                User.withUsername("rashik@test.com").password("x").roles("USER").build(), null, List.of());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("broken JSON body -> 400")
    void brokenJson_is400() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"a@b.com\", "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("missing required query param -> 400")
    void missingParam_is400() throws Exception {
        mvc.perform(get("/api/v1/khalti/callback").param("status", "Completed"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("text where a number id is expected -> 400")
    void wrongIdType_is400() throws Exception {
        mvc.perform(get("/api/v1/admin/users/abc/wallet"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("sort by a field that does not exist -> 400")
    void unknownSortField_is400() throws Exception {
        when(transactionService.getMyTransactions(anyString(), any()))
                .thenThrow(new PropertyReferenceException("hacker", TypeInformation.of(Transaction.class), List.of()));

        mvc.perform(get("/api/v1/transactions/my").param("sort", "hacker"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("two registrations with the same email at once -> 409, not 500")
    void duplicateRace_is409() throws Exception {
        when(authService.register(any()))
                .thenThrow(new DataIntegrityViolationException("duplicate key value violates unique constraint"));

        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Rashik","email":"r@test.com",
                                 "password":"password123","phoneNumber":"9800000001"}
                                """))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("transfer without Idempotency-Key header -> 400 (#12)")
    void transferWithoutIdempotencyKey_is400() throws Exception {
        mvc.perform(post("/api/v1/transactions/transfer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"receiverWalletNumber\":\"MPWALLET002\",\"amount\":100}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("wrong HTTP method -> 405")
    void wrongMethod_is405() throws Exception {
        mvc.perform(delete("/api/v1/auth/login"))
                .andExpect(status().isMethodNotAllowed());
    }
}
