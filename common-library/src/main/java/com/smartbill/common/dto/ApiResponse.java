package com.smartbill.common.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.smartbill.common.correlation.CorrelationIdUtils;
import com.smartbill.common.exception.ErrorCode;

import java.time.Instant;
import java.util.List;

/**
 * Uniform response envelope for every SmartBill REST endpoint.
 *
 * @param success       true for 2xx responses
 * @param message       short human-readable summary
 * @param data          payload; null on errors
 * @param errorCode     {@link ErrorCode#name()} on errors; null on success
 * @param errors        per-field validation errors, if any
 * @param correlationId request correlation ID, echoed for support tickets
 * @param timestamp     UTC instant the response was produced
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
        boolean success,
        String message,
        T data,
        String errorCode,
        List<FieldErrorDetail> errors,
        String correlationId,
        Instant timestamp) {

    public static <T> ApiResponse<T> success(T data) {
        return success(data, "OK");
    }

    public static <T> ApiResponse<T> success(T data, String message) {
        return new ApiResponse<>(true, message, data, null, null, CorrelationIdUtils.currentOrNull(), Instant.now());
    }

    public static <T> ApiResponse<T> error(ErrorCode code, String message) {
        return error(code, message, null, CorrelationIdUtils.currentOrNull());
    }

    public static <T> ApiResponse<T> error(ErrorCode code, String message, List<FieldErrorDetail> errors,
                                           String correlationId) {
        String text = message == null || message.isBlank() ? code.defaultMessage() : message;
        List<FieldErrorDetail> details = errors == null || errors.isEmpty() ? null : List.copyOf(errors);
        return new ApiResponse<>(false, text, null, code.name(), details, correlationId, Instant.now());
    }
}
