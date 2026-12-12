package com.smartbill.common.web;

import com.smartbill.common.correlation.CorrelationIdUtils;
import com.smartbill.common.dto.ApiResponse;
import com.smartbill.common.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps Spring Security exceptions raised inside controllers (e.g. a failed {@code @PreAuthorize})
 * to 403/401 before the catch-all in {@link GlobalExceptionHandler} can turn them into a 500.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SecurityExceptionAdvice {

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        return build(ErrorCode.FORBIDDEN, request);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiResponse<Void>> handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
        return build(ErrorCode.UNAUTHORIZED, request);
    }

    private ResponseEntity<ApiResponse<Void>> build(ErrorCode code, HttpServletRequest request) {
        Object attribute = request.getAttribute(CorrelationIdUtils.REQUEST_ATTRIBUTE);
        String correlationId = attribute != null ? attribute.toString() : CorrelationIdUtils.currentOrNull();
        return ResponseEntity.status(code.status()).body(ApiResponse.error(code, null, null, correlationId));
    }
}
