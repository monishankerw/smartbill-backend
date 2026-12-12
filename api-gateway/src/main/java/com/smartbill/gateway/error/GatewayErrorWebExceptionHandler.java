package com.smartbill.gateway.error;

import com.smartbill.common.correlation.CorrelationIdUtils;
import com.smartbill.common.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.ConnectException;
import java.util.concurrent.TimeoutException;

/**
 * Global JSON error handler for the gateway. Runs before Spring Boot's default handler (order -1)
 * and turns every failure (no route, no instance, timeout, oversized body, unexpected errors) into
 * the shared ApiResponse envelope. Upstream internals are never echoed to the client.
 */
@Component
@Order(-2)
public class GatewayErrorWebExceptionHandler implements ErrorWebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GatewayErrorWebExceptionHandler.class);

    private final ErrorResponseWriter writer;

    public GatewayErrorWebExceptionHandler(ErrorResponseWriter writer) {
        this.writer = writer;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        if (exchange.getResponse().isCommitted()) {
            return Mono.error(ex);
        }
        ErrorCode code = classify(ex);
        String message = code == ErrorCode.ROUTE_NOT_FOUND
                ? "No route for " + exchange.getRequest().getMethod() + " " + exchange.getRequest().getPath().value()
                : code.defaultMessage();
        String correlationId = exchange.getAttribute(CorrelationIdUtils.REQUEST_ATTRIBUTE);
        if (code.status().is5xxServerError()) {
            log.warn("Gateway error {} on {} {} [correlationId={}]: {}", code, exchange.getRequest().getMethod(),
                    exchange.getRequest().getPath().value(), correlationId, ex.toString());
        } else {
            log.debug("Gateway rejected {} {} with {} [correlationId={}]", exchange.getRequest().getMethod(),
                    exchange.getRequest().getPath().value(), code, correlationId);
        }
        return writer.write(exchange, code, message);
    }

    static ErrorCode classify(Throwable ex) {
        if (ex instanceof ResponseStatusException rse) {
            int status = rse.getStatusCode().value();
            return status == 404 ? ErrorCode.ROUTE_NOT_FOUND : ErrorCode.fromStatus(status);
        }
        if (ex instanceof AuthenticationException) {
            return ErrorCode.UNAUTHORIZED;
        }
        if (ex instanceof AccessDeniedException) {
            return ErrorCode.FORBIDDEN;
        }
        if (ex instanceof DataBufferLimitException) {
            return ErrorCode.PAYLOAD_TOO_LARGE;
        }
        if (ex instanceof TimeoutException) {
            return ErrorCode.GATEWAY_TIMEOUT;
        }
        if (ex instanceof ConnectException) {
            return ErrorCode.SERVICE_UNAVAILABLE;
        }
        return ErrorCode.INTERNAL_ERROR;
    }
}
