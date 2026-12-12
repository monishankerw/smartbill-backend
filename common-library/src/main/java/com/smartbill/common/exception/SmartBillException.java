package com.smartbill.common.exception;

import java.util.Objects;

/** Root of the SmartBill exception hierarchy. Every subclass carries an {@link ErrorCode}. */
public abstract class SmartBillException extends RuntimeException {

    private final ErrorCode errorCode;

    protected SmartBillException(ErrorCode errorCode, String message) {
        this(errorCode, message, null);
    }

    protected SmartBillException(ErrorCode errorCode, String message, Throwable cause) {
        super(message == null || message.isBlank() ? Objects.requireNonNull(errorCode).defaultMessage() : message, cause);
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode");
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
