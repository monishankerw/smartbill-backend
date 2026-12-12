package com.smartbill.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.smartbill.common.outbox.EventEnvelope;
import com.smartbill.common.security.RolePermissions;
import com.smartbill.common.security.SmartBillJwtAuthenticationConverter;
import com.smartbill.common.security.SmartBillRole;
import com.smartbill.user.events.UserEvents;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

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

    static String envelope(String eventType, String tenantId, String aggregateId, Object payload) {
        try {
            return MAPPER.writeValueAsString(new EventEnvelope<>(UUID.randomUUID(), eventType, 1, tenantId, "test",
                    aggregateId, Instant.now(), "corr-test-0001", payload));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String userRegistered(String tenantId, String ownerId, String primaryShopId) {
        return envelope(UserEvents.AUTH_USER_REGISTERED, tenantId, ownerId, new UserEvents.UserRegistered(ownerId,
                tenantId, "Asha Verma", "owner-" + ownerId.substring(0, 8) + "@example.com", "+919876543210",
                "Verma Stores", null, primaryShopId, Instant.now()));
    }

    static RequestPostProcessor service(String scope) {
        return jwt().jwt(j -> j.subject("smartbill-internal").claim("token_use", "service").claim("scope", scope))
                .authorities(token -> new SmartBillJwtAuthenticationConverter().convert(token).getAuthorities());
    }

    static String shop(String eventType, String tenantId, String shopId, String code, boolean primary, boolean active) {
        return envelope(eventType, tenantId, shopId, new UserEvents.ShopChanged(shopId, tenantId, "Shop " + code, code,
                null, "Maharashtra", "27", "Pune", primary, active, Instant.now()));
    }
}
