package com.smartbill.product;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.smartbill.common.outbox.EventEnvelope;
import com.smartbill.common.security.RolePermissions;
import com.smartbill.common.security.SmartBillJwtAuthenticationConverter;
import com.smartbill.common.security.SmartBillRole;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

final class TestSupport {

    static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private TestSupport() {
    }

    static RequestPostProcessor user(String tenantId, String role) {
        List<String> permissions = new ArrayList<>(RolePermissions.forRoles(List.of(SmartBillRole.valueOf(role))));
        return jwt().jwt(j -> j.subject(UUID.randomUUID().toString()).claim("tenant_id", tenantId)
                        .claim("roles", List.of(role)).claim("shop_ids", List.of()).claim("permissions", permissions))
                .authorities(token -> new SmartBillJwtAuthenticationConverter().convert(token).getAuthorities());
    }

    static RequestPostProcessor service(String scope) {
        return jwt().jwt(j -> j.subject("smartbill-internal").claim("token_use", "service").claim("scope", scope))
                .authorities(token -> new SmartBillJwtAuthenticationConverter().convert(token).getAuthorities());
    }

    static String tenantCreated(String tenantId) {
        try {
            return MAPPER.writeValueAsString(new EventEnvelope<>(UUID.randomUUID(), "tenant.tenant-created", 1, tenantId,
                    "tenant", tenantId, Instant.now(), null, Map.of("tenantId", tenantId, "businessName", "Test Mart")));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** A tiny but structurally valid PNG (1x1). */
    static final byte[] PNG = java.util.Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==");
}
