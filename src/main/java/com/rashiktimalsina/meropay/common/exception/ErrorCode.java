package com.rashiktimalsina.meropay.common.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    USER_NOT_FOUND("User not found", HttpStatus.NOT_FOUND),
    USER_ALREADY_EXISTS("User already exists", HttpStatus.CONFLICT),
    INVALID_CREDENTIALS("Invalid credentials", HttpStatus.UNAUTHORIZED),
    UNAUTHORIZED("Unauthorized access", HttpStatus.UNAUTHORIZED),

    WALLET_NOT_FOUND("Wallet not found", HttpStatus.NOT_FOUND),
    WALLET_ALREADY_EXISTS("Wallet already exists", HttpStatus.CONFLICT),
    WALLET_INACTIVE("Wallet is inactive", HttpStatus.FORBIDDEN),
    INSUFFICIENT_BALANCE("Insufficient wallet balance", HttpStatus.BAD_REQUEST),

    TRANSACTION_FAILED("Transaction failed", HttpStatus.INTERNAL_SERVER_ERROR),
    PAYMENT_NOT_FOUND("Payment not found", HttpStatus.NOT_FOUND),
    PAYMENT_NOT_COMPLETED("Payment not completed", HttpStatus.BAD_REQUEST),
    PAYMENT_AMOUNT_MISMATCH("Paid amount does not match", HttpStatus.BAD_REQUEST),
    IDEMPOTENCY_KEY_REUSED("Idempotency key was already used for a different transfer", HttpStatus.CONFLICT),
    INVALID_AMOUNT("Amount must be greater than zero", HttpStatus.BAD_REQUEST),

    VALIDATION_FAILED("Validation failed", HttpStatus.BAD_REQUEST),
    INTERNAL_ERROR("Internal server error", HttpStatus.INTERNAL_SERVER_ERROR);

    private final String message;
    private final HttpStatus status;
}