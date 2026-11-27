package com.rashiktimalsina.meropay.user.service;

import com.rashiktimalsina.meropay.common.exception.ErrorCode;
import com.rashiktimalsina.meropay.common.exception.MeroPayException;
import com.rashiktimalsina.meropay.user.dto.AuthResponse;
import com.rashiktimalsina.meropay.user.dto.LoginRequest;
import com.rashiktimalsina.meropay.user.dto.RegisterRequest;
import com.rashiktimalsina.meropay.user.repository.UserRepository;
import com.rashiktimalsina.meropay.wallet.repository.WalletRepository;
import com.rashiktimalsina.meropay.transaction.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

// Bug #13: "Ram@Test.com" and "ram@test.com" are the same inbox, so they must be the same account.
@Testcontainers
@SpringBootTest(properties = {
        "app.jwt.secret=test-secret-key-that-is-at-least-32-bytes-long!!",
        "app.jwt.expiration=3600000",
        "khalti.secret-key=test-khalti-key",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false"
})
class EmailCaseInsensitiveTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    private static final String PASSWORD = "password123";

    @Autowired private AuthService authService;
    @Autowired private UserDetailsServiceImpl userDetailsService;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private WalletRepository walletRepository;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    void setUp() {
        transactionRepository.deleteAll();
        walletRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("same email with different capital letters -> second registration rejected")
    void sameEmailDifferentCase_isDuplicate() {
        authService.register(register("ram@test.com", "9800000001"));

        MeroPayException ex = assertThrows(MeroPayException.class,
                () -> authService.register(register("RAM@Test.com", "9800000002")));

        assertEquals(ErrorCode.USER_ALREADY_EXISTS, ex.getErrorCode());
        assertEquals(1, userRepository.count());
    }

    @Test
    @DisplayName("email with spaces around it -> same account as without spaces")
    void emailWithSpaces_isDuplicate() {
        authService.register(register("ram@test.com", "9800000001"));

        assertThrows(MeroPayException.class,
                () -> authService.register(register("  ram@test.com ", "9800000002")));
        assertEquals(1, userRepository.count());
    }

    @Test
    @DisplayName("email is saved in lowercase")
    void email_isSavedLowercase() {
        AuthResponse response = authService.register(register("Ram@Test.COM", "9800000001"));

        assertEquals("ram@test.com", response.getEmail());
        assertEquals("ram@test.com", userRepository.findAll().get(0).getEmail());
    }

    @Test
    @DisplayName("login works no matter how the email is capitalised")
    void login_ignoresCase() {
        authService.register(register("ram@test.com", "9800000001"));

        assertDoesNotThrow(() -> authService.login(login("RAM@test.com")));
        assertDoesNotThrow(() -> authService.login(login(" Ram@Test.com ")));
    }

    @Test
    @DisplayName("loadUserByUsername ignores case")
    void loadUser_ignoresCase() {
        authService.register(register("ram@test.com", "9800000001"));

        assertEquals("ram@test.com", userDetailsService.loadUserByUsername("RAM@TEST.COM").getUsername());
    }

    // ---------- helpers ----------

    private RegisterRequest register(String email, String phone) {
        RegisterRequest request = new RegisterRequest();
        request.setFullName("Ram");
        request.setEmail(email);
        request.setPassword(PASSWORD);
        request.setPhoneNumber(phone);
        return request;
    }

    private LoginRequest login(String email) {
        LoginRequest request = new LoginRequest();
        request.setEmail(email);
        request.setPassword(PASSWORD);
        return request;
    }
}
