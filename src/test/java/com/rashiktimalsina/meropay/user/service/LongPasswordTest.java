package com.rashiktimalsina.meropay.user.service;

import com.rashiktimalsina.meropay.common.config.JwtUtil;
import com.rashiktimalsina.meropay.common.exception.ErrorCode;
import com.rashiktimalsina.meropay.common.exception.MeroPayException;
import com.rashiktimalsina.meropay.user.dto.RegisterRequest;
import com.rashiktimalsina.meropay.user.repository.UserRepository;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

// Bug #9: BCrypt can't hash more than 72 bytes; that must be a 400, not a 500.
class LongPasswordTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
    private final AuthService authService = new AuthService(mock(UserRepository.class),
            new BCryptPasswordEncoder(), mock(JwtUtil.class), mock(AuthenticationManager.class));

    @Test
    @DisplayName("DTO: 73-character password is rejected")
    void dto_rejects73Chars() {
        assertFalse(validator.validate(request("a".repeat(73))).isEmpty());
    }

    @Test
    @DisplayName("service: 73-character password -> VALIDATION_FAILED, not BCrypt crash")
    void service_rejects73Chars() {
        assertValidationFailed(request("a".repeat(73)));
    }

    @Test
    @DisplayName("service: 30 Nepali letters = 90 bytes -> VALIDATION_FAILED")
    void service_rejectsTooManyBytes() {
        assertValidationFailed(request("क".repeat(30)));   // 1 letter = 3 bytes in UTF-8
    }

    private void assertValidationFailed(RegisterRequest request) {
        Throwable thrown = assertThrows(Throwable.class, () -> authService.register(request));
        if (!(thrown instanceof MeroPayException ex)) {
            throw new AssertionError("expected MeroPayException but got " + thrown, thrown);
        }
        assertEquals(ErrorCode.VALIDATION_FAILED, ex.getErrorCode());
    }

    private RegisterRequest request(String password) {
        RegisterRequest request = new RegisterRequest();
        request.setFullName("Rashik");
        request.setEmail("r@test.com");
        request.setPassword(password);
        request.setPhoneNumber("9800000001");
        return request;
    }
}
