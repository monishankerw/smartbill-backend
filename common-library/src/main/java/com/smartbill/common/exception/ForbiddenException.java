package com.smartbill.common.exception;

/** The caller is authenticated but may not touch this tenant, shop or action (HTTP 403). */
public class ForbiddenException extends SmartBillException {

    public ForbiddenException(String message) {
        super(ErrorCode.FORBIDDEN, message);
    }

    public ForbiddenException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
