package com.smartbill.product;

import com.fasterxml.jackson.databind.JsonNode;
import com.jayway.jsonpath.JsonPath;
import com.smartbill.product.messaging.TenantEventsListener;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A fresh tenant (with default units seeded through the tenant-created event) for every test. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class ProductTestBase {

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    protected TenantEventsListener tenantListener;

    protected String tenantId;
    protected String pcs;
    protected String kg;

    @BeforeEach
    void freshTenant() throws Exception {
        tenantId = UUID.randomUUID().toString();
        tenantListener.onMessage(new ConsumerRecord<>("smartbill.tenant.tenants", 0, 0, tenantId,
                TestSupport.tenantCreated(tenantId)));
        String units = mvc.perform(get("/api/v1/units").with(owner())).andReturn().getResponse().getContentAsString();
        pcs = JsonPath.<List<String>>read(units, "$.data[?(@.code == 'PCS')].id").getFirst();
        kg = JsonPath.<List<String>>read(units, "$.data[?(@.code == 'KG')].id").getFirst();
    }

    protected RequestPostProcessor owner() {
        return TestSupport.user(tenantId, "SHOP_OWNER");
    }

    protected static String productJson(String name, String sku, String barcode, String unitId, String gst,
                                        String mrp, String selling, boolean includesTax) {
        return """
                {"name":"%s","sku":"%s",%s"unitId":"%s","hsnCode":"1006","gstRate":%s,%s"purchasePrice":40,
                 "sellingPrice":%s,"priceIncludesTax":%s,"reorderLevel":5}"""
                .formatted(name, sku, barcode == null ? "" : "\"barcode\":\"" + barcode + "\",", unitId, gst,
                        mrp == null ? "" : "\"mrp\":" + mrp + ",", selling, includesTax);
    }

    protected String createProduct(String name, String sku, String barcode) throws Exception {
        String body = mvc.perform(post("/api/v1/products").with(owner()).contentType(MediaType.APPLICATION_JSON)
                        .content(productJson(name, sku, barcode, pcs, "5", "60", "55", true)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.data.id");
    }

    protected List<String> outboxTypes(String productId) {
        return jdbc.queryForList("select event_type from outbox_events where aggregate_id = ? order by created_at, id",
                String.class, productId);
    }

    protected JsonNode lastOutbox(String productId) throws Exception {
        List<String> rows = jdbc.queryForList(
                "select payload from outbox_events where aggregate_id = ? order by created_at desc, id desc",
                String.class, productId);
        return TestSupport.MAPPER.readTree(rows.getFirst()).get("payload");
    }
}
