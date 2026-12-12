package com.smartbill.tenant;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.smartbill.common.outbox.EventEnvelope;
import com.smartbill.common.security.RolePermissions;
import com.smartbill.common.security.SmartBillJwtAuthenticationConverter;
import com.smartbill.common.security.SmartBillRole;
import com.smartbill.tenant.events.TenantEvents;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

/** Builds verified-JWT principals and event envelopes for tests. */
final class TestSupport {

    static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private TestSupport() {
    }

    static RequestPostProcessor user(String tenantId, String userId, List<String> roles, List<String> shopIds) {
        List<String> permissions = new ArrayList<>(RolePermissions.forRoles(
                roles.stream().map(SmartBillRole::valueOf).toList()));
        return jwt().jwt(j -> {
            j.subject(userId).claim("roles", roles).claim("shop_ids", shopIds).claim("permissions", permissions);
            if (tenantId != null) {
                j.claim("tenant_id", tenantId);
            }
        }).authorities(token -> new SmartBillJwtAuthenticationConverter().convert(token).getAuthorities());
    }

    /** A client_credentials token of an internal service. */
    static RequestPostProcessor service(String scope) {
        return jwt().jwt(j -> j.subject("smartbill-internal").claim("token_use", "service").claim("scope", scope))
                .authorities(token -> new SmartBillJwtAuthenticationConverter().convert(token).getAuthorities());
    }

    static RequestPostProcessor owner(Fixture f) {
        return user(f.tenantId, f.ownerId, List.of("SHOP_OWNER"), List.of());
    }

    static String userRegisteredJson(String tenantId, String ownerId, String businessName, String gstin) {
        try {
            return MAPPER.writeValueAsString(new EventEnvelope<>(UUID.randomUUID(), TenantEvents.AUTH_USER_REGISTERED, 1,
                    tenantId, "user", ownerId, Instant.now(), "corr-test-0001",
                    new TenantEvents.UserRegistered(ownerId, tenantId, "Asha Verma", "asha@example.com",
                            "+919876543210", businessName, gstin, UUID.randomUUID().toString(), Instant.now())));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** A freshly registered tenant. */
    static final class Fixture {
        final String tenantId = UUID.randomUUID().toString();
        final String ownerId = UUID.randomUUID().toString();
    }
}
