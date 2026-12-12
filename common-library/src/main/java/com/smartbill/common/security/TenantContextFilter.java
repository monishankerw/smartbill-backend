package com.smartbill.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbill.common.correlation.CorrelationIdUtils;
import com.smartbill.common.dto.ApiResponse;
import com.smartbill.common.exception.SmartBillException;
import com.smartbill.common.tenant.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Populates {@link TenantContext} from the JWT that Spring Security has already verified, and
 * clears it when the request ends. It must run after the security filter chain. It ignores any
 * tenant header a client sends: the only inputs are the verified token and the shop selector
 * header, which is checked against the token's {@code shop_ids} claim.
 */
public class TenantContextFilter extends OncePerRequestFilter {

    private final ObjectMapper objectMapper;

    public TenantContextFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)) {
            chain.doFilter(request, response);
            return;
        }
        try {
            TenantContext.set(JwtTenantClaimsExtractor.extract(
                    jwtAuthentication.getToken().getClaims(), request.getHeader(JwtClaimNames.SHOP_HEADER)));
        } catch (SmartBillException e) {
            writeError(request, response, e);
            return;
        }
        try {
            chain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }

    private void writeError(HttpServletRequest request, HttpServletResponse response, SmartBillException e)
            throws IOException {
        Object attribute = request.getAttribute(CorrelationIdUtils.REQUEST_ATTRIBUTE);
        String correlationId = attribute != null ? attribute.toString() : CorrelationIdUtils.currentOrNull();
        response.setStatus(e.getErrorCode().status().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getOutputStream(),
                ApiResponse.error(e.getErrorCode(), e.getMessage(), null, correlationId));
    }
}
