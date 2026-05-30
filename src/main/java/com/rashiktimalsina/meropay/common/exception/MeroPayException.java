package com.rashiktimalsina.meropay.common.exception;

import lombok.Getter;

/**
 * @author RashikTimalsina
 * @created 30/05/2026
 */
@Getter
public class MeroPayException extends RuntimeException {

    private final ErrorCode errorCode;

    public MeroPayException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }

    public MeroPayException(ErrorCode errorCode, String customMessage) {
        super(customMessage);
        this.errorCode = errorCode;
    }
}
