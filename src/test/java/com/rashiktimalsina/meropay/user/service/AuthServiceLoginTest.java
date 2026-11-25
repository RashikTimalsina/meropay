package com.rashiktimalsina.meropay.user.service;

import com.rashiktimalsina.meropay.common.config.JwtUtil;
import com.rashiktimalsina.meropay.common.exception.ErrorCode;
import com.rashiktimalsina.meropay.common.exception.MeroPayException;
import com.rashiktimalsina.meropay.user.dto.LoginRequest;
import com.rashiktimalsina.meropay.user.entity.Role;
import com.rashiktimalsina.meropay.user.entity.User;
import com.rashiktimalsina.meropay.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// Bug #8: login failures must be 401 "Invalid credentials", never 500.
// Uses the real Spring Security login code; only the database is mocked.
class AuthServiceLoginTest {

    private static final String EMAIL = "rashik@test.com";
    private static final String PASSWORD = "correct-password";

    private final UserRepository userRepository = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final UserDetailsServiceImpl userDetailsService = new UserDetailsServiceImpl(userRepository);
    private AuthService authService;

    @BeforeEach
    void setUp() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        authService = new AuthService(userRepository, passwordEncoder, mock(JwtUtil.class),
                new ProviderManager(provider));
    }

    @Test
    @DisplayName("unknown email -> 401 Invalid credentials")
    void unknownEmail_isInvalidCredentials() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertInvalidCredentials(login(PASSWORD));
    }

    @Test
    @DisplayName("wrong password -> 401 Invalid credentials")
    void wrongPassword_isInvalidCredentials() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user(true)));

        assertInvalidCredentials(login("wrong-password"));
    }

    @Test
    @DisplayName("password longer than 72 bytes at login -> 401 Invalid credentials (#9)")
    void tooLongPassword_isInvalidCredentials() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user(true)));

        assertInvalidCredentials(login("a".repeat(100)));
    }

    @Test
    @DisplayName("disabled account -> 401 Invalid credentials")
    void disabledUser_isInvalidCredentials() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user(false)));

        assertInvalidCredentials(login(PASSWORD));
    }

    @Test
    @DisplayName("loadUserByUsername with unknown email throws Spring's UsernameNotFoundException")
    void loadUser_unknownEmail_throwsUsernameNotFound() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class, () -> userDetailsService.loadUserByUsername(EMAIL));
    }

    // ---------- helpers ----------

    private Throwable login(String password) {
        LoginRequest request = new LoginRequest();
        request.setEmail(EMAIL);
        request.setPassword(password);
        return assertThrows(Throwable.class, () -> authService.login(request));
    }

    private void assertInvalidCredentials(Throwable thrown) {
        MeroPayException ex = assertInstanceOfMeroPay(thrown);
        assertEquals(ErrorCode.INVALID_CREDENTIALS, ex.getErrorCode());
    }

    private MeroPayException assertInstanceOfMeroPay(Throwable thrown) {
        if (thrown instanceof MeroPayException ex) {
            return ex;
        }
        throw new AssertionError("expected MeroPayException but got " + thrown.getClass().getSimpleName()
                + " (the global handler turns this into a 500)", thrown);
    }

    private User user(boolean enabled) {
        return User.builder()
                .email(EMAIL)
                .password(passwordEncoder.encode(PASSWORD))
                .fullName("Test User")
                .phoneNumber("9800000001")
                .role(Role.ROLE_USER)
                .enabled(enabled)
                .build();
    }
}
