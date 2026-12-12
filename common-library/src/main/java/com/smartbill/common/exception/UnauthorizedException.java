package com.smartbill.common.exception;

/** The caller is not authenticated, or the token lacks the claims a request needs (HTTP 401). */
public class UnauthorizedException extends SmartBillException {

    public UnauthorizedException(String message) {
        super(ErrorCode.UNAUTHORIZED, message);
    }

    public UnauthorizedException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
