package com.smartbill.common.correlation;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Servlet filter that binds the request's correlation ID to the MDC for the duration of the
 * request, exposes it as a request attribute and echoes it in the response header.
 */
public class CorrelationIdFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String correlationId = CorrelationIdUtils.resolve(request.getHeader(CorrelationIdUtils.HEADER));
        MDC.put(CorrelationIdUtils.MDC_KEY, correlationId);
        request.setAttribute(CorrelationIdUtils.REQUEST_ATTRIBUTE, correlationId);
        response.setHeader(CorrelationIdUtils.HEADER, correlationId);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(CorrelationIdUtils.MDC_KEY);
        }
    }

    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }
}
