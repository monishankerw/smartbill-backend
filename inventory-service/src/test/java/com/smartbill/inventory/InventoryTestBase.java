package com.smartbill.inventory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.smartbill.common.outbox.EventEnvelope;
import com.smartbill.common.security.RolePermissions;
import com.smartbill.common.security.SmartBillJwtAuthenticationConverter;
import com.smartbill.common.security.SmartBillRole;
import com.smartbill.inventory.messaging.InventoryEventsListener;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Per test: a new tenant with two active shops and four products synchronised through the same
 * events the real services publish (PCS with reorder level 5, KG decimal, untracked, archived).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class InventoryTestBase {

    static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    protected InventoryEventsListener listener;

    protected String tenantId;
    protected String shop1;
    protected String shop2;
    protected String rice;
    protected String sugar;
    protected String service;
    protected String retired;

    @BeforeEach
    void setUpTenant() {
        tenantId = UUID.randomUUID().toString();
        shop1 = UUID.randomUUID().toString();
        shop2 = UUID.randomUUID().toString();
        rice = UUID.randomUUID().toString();
        sugar = UUID.randomUUID().toString();
        service = UUID.randomUUID().toString();
        retired = UUID.randomUUID().toString();
        shopEvent(shop1, "MAIN", true);
        shopEvent(shop2, "BR01", true);
        productEvent(rice, "RICE-1", "PCS", false, true, new BigDecimal("5"), "ACTIVE");
        productEvent(sugar, "SUGAR-L", "KG", true, true, null, "ACTIVE");
        productEvent(service, "GIFT-WRAP", "PCS", false, false, null, "ACTIVE");
        productEvent(retired, "OLD-1", "PCS", false, true, null, "ARCHIVED");
    }

    protected void deliver(String type, String aggregateId, Object payload) {
        try {
            String json = MAPPER.writeValueAsString(new EventEnvelope<>(UUID.randomUUID(), type, 1, tenantId, "x",
                    aggregateId, Instant.now(), null, payload));
            listener.onMessage(new ConsumerRecord<>("t", 0, 0, aggregateId, json));
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    protected void shopEvent(String shopId, String code, boolean active) {
        Map<String, Object> shop = new LinkedHashMap<>();
        shop.put("shopId", shopId);
        shop.put("tenantId", tenantId);
        shop.put("name", "Shop " + code);
        shop.put("code", code);
        shop.put("active", active);
        deliver("tenant.shop-created", shopId, shop);
    }

    protected void productEvent(String id, String sku, String unit, boolean decimal, boolean tracked, BigDecimal reorder,
                                String status) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("productId", id);
        p.put("tenantId", tenantId);
        p.put("name", "Product " + sku);
        p.put("sku", sku);
        p.put("unitCode", unit);
        p.put("allowDecimalQuantity", decimal);
        p.put("trackInventory", tracked);
        p.put("reorderLevel", reorder);
        p.put("status", status);
        deliver("product.product-created", id, p);
    }

    protected RequestPostProcessor user(String role, List<String> shops) {
        List<String> permissions = new ArrayList<>(RolePermissions.forRoles(List.of(SmartBillRole.valueOf(role))));
        return jwt().jwt(j -> j.subject(UUID.randomUUID().toString()).claim("tenant_id", tenantId)
                        .claim("roles", List.of(role)).claim("shop_ids", shops).claim("permissions", permissions))
                .authorities(token -> new SmartBillJwtAuthenticationConverter().convert(token).getAuthorities());
    }

    protected RequestPostProcessor owner() {
        return user("SHOP_OWNER", List.of(shop1, shop2));
    }

    protected RequestPostProcessor serviceToken() {
        return jwt().jwt(j -> j.subject("smartbill-internal").claim("token_use", "service")
                        .claim("scope", "internal.read internal.write"))
                .authorities(token -> new SmartBillJwtAuthenticationConverter().convert(token).getAuthorities());
    }

    protected ResultActions write(String path, String body) throws Exception {
        return mvc.perform(post(path).with(owner()).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    protected ResultActions internal(String path, String body) throws Exception {
        return mvc.perform(post(path).with(serviceToken()).header("X-Tenant-Id", tenantId)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    protected BigDecimal onHand(String shopId, String productId) {
        List<BigDecimal> rows = jdbc.queryForList(
                "select on_hand from stock_levels where tenant_id = ? and shop_id = ? and product_id = ?",
                BigDecimal.class, tenantId, shopId, productId);
        return rows.isEmpty() ? BigDecimal.ZERO : rows.getFirst();
    }

    protected BigDecimal reserved(String shopId, String productId) {
        return jdbc.queryForObject("select reserved from stock_levels where tenant_id = ? and shop_id = ? and product_id = ?",
                BigDecimal.class, tenantId, shopId, productId);
    }

    protected List<String> outboxTypes() {
        return jdbc.queryForList("select event_type from outbox_events where tenant_id = ? order by created_at, id",
                String.class, tenantId);
    }

    protected JsonNode json(ResultActions actions) throws Exception {
        return MAPPER.readTree(actions.andReturn().getResponse().getContentAsString());
    }

    protected String stockIn(String shopId, String productId, String qty, String batch, String expiry) throws Exception {
        return """
                {"shopId":"%s","items":[{"productId":"%s","quantity":%s%s%s}]}""".formatted(shopId, productId, qty,
                batch == null ? "" : ",\"batchNo\":\"" + batch + "\"", expiry == null ? "" : ",\"expiryDate\":\"" + expiry + "\"");
    }
}
