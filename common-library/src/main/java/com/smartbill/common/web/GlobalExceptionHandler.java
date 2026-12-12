package com.smartbill.common.web;

import com.smartbill.common.correlation.CorrelationIdUtils;
import com.smartbill.common.dto.ApiResponse;
import com.smartbill.common.dto.FieldErrorDetail;
import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.exception.SmartBillException;
import com.smartbill.common.exception.ValidationException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;

/**
 * Maps exceptions in servlet services to the {@link ApiResponse} envelope. Internal details are
 * logged with the correlation ID but never returned to the client.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(SmartBillException.class)
    public ResponseEntity<ApiResponse<Void>> handleSmartBill(SmartBillException ex, HttpServletRequest request) {
        List<FieldErrorDetail> details = ex instanceof ValidationException ve ? ve.getFieldErrors() : null;
        if (ex.getErrorCode().status().is5xxServerError()) {
            log.error("Request {} {} failed: {}", request.getMethod(), request.getRequestURI(), ex.getMessage(), ex);
        } else {
            log.debug("Request {} {} rejected: {} {}", request.getMethod(), request.getRequestURI(),
                    ex.getErrorCode(), ex.getMessage());
        }
        return build(ex.getErrorCode(), ex.getMessage(), details, request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleBodyValidation(MethodArgumentNotValidException ex,
                                                                  HttpServletRequest request) {
        List<FieldErrorDetail> details = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldErrorDetail(error.getField(), error.getDefaultMessage()))
                .toList();
        List<FieldErrorDetail> global = ex.getBindingResult().getGlobalErrors().stream()
                .map(error -> new FieldErrorDetail(error.getObjectName(), error.getDefaultMessage()))
                .toList();
        return build(ErrorCode.VALIDATION_FAILED, null, concat(details, global), request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleConstraintViolation(ConstraintViolationException ex,
                                                                       HttpServletRequest request) {
        List<FieldErrorDetail> details = ex.getConstraintViolations().stream()
                .map(v -> new FieldErrorDetail(v.getPropertyPath().toString(), v.getMessage()))
                .toList();
        return build(ErrorCode.VALIDATION_FAILED, null, details, request);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodValidation(HandlerMethodValidationException ex,
                                                                    HttpServletRequest request) {
        List<FieldErrorDetail> details = ex.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> new FieldErrorDetail(result.getMethodParameter().getParameterName(),
                                error.getDefaultMessage())))
                .toList();
        return build(ErrorCode.VALIDATION_FAILED, null, details, request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnreadable(HttpMessageNotReadableException ex,
                                                              HttpServletRequest request) {
        return build(ErrorCode.MALFORMED_REQUEST, null, null, request);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingParameter(MissingServletRequestParameterException ex,
                                                                    HttpServletRequest request) {
        return build(ErrorCode.BAD_REQUEST, "Missing request parameter '" + ex.getParameterName() + "'",
                List.of(new FieldErrorDetail(ex.getParameterName(), "is required")), request);
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingHeader(MissingRequestHeaderException ex,
                                                                 HttpServletRequest request) {
        return build(ErrorCode.BAD_REQUEST, "Missing request header '" + ex.getHeaderName() + "'", null, request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException ex,
                                                                HttpServletRequest request) {
        return build(ErrorCode.BAD_REQUEST, "Invalid value for '" + ex.getName() + "'",
                List.of(new FieldErrorDetail(ex.getName(), "has an invalid format")), request);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex,
                                                                      HttpServletRequest request) {
        return build(ErrorCode.METHOD_NOT_ALLOWED, "Method " + ex.getMethod() + " is not supported here", null, request);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMediaType(HttpMediaTypeNotSupportedException ex,
                                                             HttpServletRequest request) {
        return build(ErrorCode.UNSUPPORTED_MEDIA_TYPE, null, null, request);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNoResource(NoResourceFoundException ex, HttpServletRequest request) {
        return build(ErrorCode.RESOURCE_NOT_FOUND, "No endpoint " + request.getMethod() + " " + request.getRequestURI(),
                null, request);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleUploadSize(MaxUploadSizeExceededException ex,
                                                              HttpServletRequest request) {
        return build(ErrorCode.PAYLOAD_TOO_LARGE, null, null, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Unhandled error on {} {}", request.getMethod(), request.getRequestURI(), ex);
        return build(ErrorCode.INTERNAL_ERROR, null, null, request);
    }

    private ResponseEntity<ApiResponse<Void>> build(ErrorCode code, String message, List<FieldErrorDetail> details,
                                                    HttpServletRequest request) {
        Object attribute = request.getAttribute(CorrelationIdUtils.REQUEST_ATTRIBUTE);
        String correlationId = attribute != null ? attribute.toString() : CorrelationIdUtils.currentOrNull();
        return ResponseEntity.status(code.status()).body(ApiResponse.error(code, message, details, correlationId));
    }

    private static List<FieldErrorDetail> concat(List<FieldErrorDetail> a, List<FieldErrorDetail> b) {
        if (b.isEmpty()) {
            return a;
        }
        return java.util.stream.Stream.concat(a.stream(), b.stream()).toList();
    }
}
