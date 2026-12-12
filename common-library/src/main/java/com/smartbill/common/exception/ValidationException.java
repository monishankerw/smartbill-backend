package com.smartbill.common.exception;

import com.smartbill.common.dto.FieldErrorDetail;

import java.util.List;

/** Input failed validation that annotations could not express. Carries per-field details. */
public class ValidationException extends SmartBillException {

    private final List<FieldErrorDetail> fieldErrors;

    public ValidationException(String message) {
        this(message, List.of());
    }

    public ValidationException(String field, String message) {
        this(message, List.of(new FieldErrorDetail(field, message)));
    }

    public ValidationException(String message, List<FieldErrorDetail> fieldErrors) {
        super(ErrorCode.VALIDATION_FAILED, message);
        this.fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
    }

    public List<FieldErrorDetail> getFieldErrors() {
        return fieldErrors;
    }
}
