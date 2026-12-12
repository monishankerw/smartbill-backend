package com.smartbill.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbill.common.tenant.TenantContext;
import com.smartbill.common.tenant.TenantPrincipal;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class TenantContextFilterTest {

    private final TenantContextFilter filter = new TenantContextFilter(new ObjectMapper().findAndRegisterModules());

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private static void authenticate(String tenantId) {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject("user-42")
                .claim("tenant_id", tenantId)
                .claim("roles", List.of("CASHIER"))
                .claim("shop_ids", List.of("shop-1"))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    private static MockFilterChain capturing(AtomicReference<TenantPrincipal> seen) {
        return new MockFilterChain(new HttpServlet() {
            @Override
            protected void service(HttpServletRequest req, HttpServletResponse res) {
                seen.set(TenantContext.current().orElse(null));
            }
        });
    }

    @Test
    void tenantComesFromJwtNotFromHeaders() throws Exception {
        authenticate("tenant-from-jwt");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/products");
        request.addHeader("X-Tenant-Id", "tenant-spoofed");
        AtomicReference<TenantPrincipal> seen = new AtomicReference<>();

        filter.doFilter(request, new MockHttpServletResponse(), capturing(seen));

        assertThat(seen.get().tenantId()).isEqualTo("tenant-from-jwt");
        assertThat(seen.get().activeShopId()).isEqualTo("shop-1");
        assertThat(TenantContext.current()).as("cleared after request").isEmpty();
    }

    @Test
    void foreignShopHeaderIsRejectedWith403Json() throws Exception {
        authenticate("tenant-a");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/products");
        request.addHeader("X-Shop-Id", "shop-999");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<TenantPrincipal> seen = new AtomicReference<>();

        filter.doFilter(request, response, capturing(seen));

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains("\"errorCode\":\"SHOP_ACCESS_DENIED\"");
        assertThat(seen.get()).as("chain not invoked").isNull();
    }

    @Test
    void unauthenticatedRequestsPassThroughWithoutContext() throws Exception {
        AtomicReference<TenantPrincipal> seen = new AtomicReference<>();
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest(), response, capturing(seen));
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(seen.get()).isNull();
    }

    private static void authenticateService() {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "RS256").subject("smartbill-internal")
                .claim("token_use", "service").claim("scope", "internal.read internal.write")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @Test
    void serviceTokensActForTheTenantHeaderOnInternalPathsOnly() throws Exception {
        authenticateService();
        MockHttpServletRequest internal = new MockHttpServletRequest("GET", "/internal/v1/shops/1");
        internal.setRequestURI("/internal/v1/shops/1");
        internal.addHeader("X-Tenant-Id", "tenant-x");
        AtomicReference<TenantPrincipal> seen = new AtomicReference<>();
        filter.doFilter(internal, new MockHttpServletResponse(), capturing(seen));
        assertThat(seen.get().tenantId()).isEqualTo("tenant-x");
        assertThat(seen.get().userId()).isEqualTo("service:smartbill-internal");

        MockHttpServletRequest publicApi = new MockHttpServletRequest("GET", "/api/v1/shops");
        publicApi.setRequestURI("/api/v1/shops");
        publicApi.addHeader("X-Tenant-Id", "tenant-x");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<TenantPrincipal> none = new AtomicReference<>();
        filter.doFilter(publicApi, response, capturing(none));
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(none.get()).isNull();
    }
}
