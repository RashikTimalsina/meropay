package com.rashiktimalsina.meropay.common.validation;

import com.rashiktimalsina.meropay.khalti.dto.TopUpRequest;
import com.rashiktimalsina.meropay.transaction.dto.TransferRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks the @Valid rules on request DTOs (what the controller rejects with 400).
 * No Spring and no database: just the Bean Validation engine.
 */
class AmountValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.005", "10.123", "99.999", "1.500"})
    @DisplayName("transfer: more than 2 decimals is rejected")
    void transfer_rejectsMoreThanTwoDecimals(String amount) {
        assertFalse(validator.validate(transfer(amount)).isEmpty(),
                amount + " should be invalid");
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "1.5", "1.50", "250.75"})
    @DisplayName("transfer: up to 2 decimals is accepted")
    void transfer_acceptsUpToTwoDecimals(String amount) {
        assertTrue(validator.validate(transfer(amount)).isEmpty(),
                amount + " should be valid");
    }

    @Test
    @DisplayName("top-up: more than 2 decimals is rejected")
    void topUp_rejectsMoreThanTwoDecimals() {
        TopUpRequest request = new TopUpRequest();
        request.setAmount(new BigDecimal("10.005"));
        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    @DisplayName("top-up: 2 decimals is accepted")
    void topUp_acceptsTwoDecimals() {
        TopUpRequest request = new TopUpRequest();
        request.setAmount(new BigDecimal("10.50"));
        assertTrue(validator.validate(request).isEmpty());
    }

    private TransferRequest transfer(String amount) {
        TransferRequest request = new TransferRequest();
        request.setReceiverWalletNumber("MP1234567890");
        request.setAmount(new BigDecimal(amount));
        return request;
    }
}
