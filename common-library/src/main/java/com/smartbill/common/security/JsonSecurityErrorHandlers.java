package com.smartbill.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbill.common.correlation.CorrelationIdUtils;
import com.smartbill.common.dto.ApiResponse;
import com.smartbill.common.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Servlet 401/403 handlers that answer with the shared {@link ApiResponse} JSON envelope. */
public final class JsonSecurityErrorHandlers {

    private JsonSecurityErrorHandlers() {
    }

    public static AuthenticationEntryPoint authenticationEntryPoint(ObjectMapper objectMapper) {
        return (request, response, ex) -> {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            ErrorCode code = ex instanceof OAuth2AuthenticationException ? ErrorCode.INVALID_TOKEN : ErrorCode.UNAUTHORIZED;
            write(objectMapper, request, response, code);
        };
    }

    public static AccessDeniedHandler accessDeniedHandler(ObjectMapper objectMapper) {
        return (request, response, ex) -> write(objectMapper, request, response, ErrorCode.FORBIDDEN);
    }

    static void write(ObjectMapper objectMapper, HttpServletRequest request, HttpServletResponse response,
                      ErrorCode code) throws IOException {
        if (response.isCommitted()) {
            return;
        }
        Object attribute = request.getAttribute(CorrelationIdUtils.REQUEST_ATTRIBUTE);
        String correlationId = attribute != null ? attribute.toString() : CorrelationIdUtils.currentOrNull();
        response.setStatus(code.status().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getOutputStream(), ApiResponse.error(code, null, null, correlationId));
    }
}
