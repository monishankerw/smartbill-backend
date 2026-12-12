package com.smartbill.product;

import com.jayway.jsonpath.JsonPath;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProductApiIntegrationTest extends ProductTestBase {

    @Test
    void tenantCreatedEventSeedsDefaultUnitsOnlyOnce() throws Exception {
        tenantListener.onMessage(new ConsumerRecord<>("t", 0, 1, tenantId, TestSupport.tenantCreated(tenantId)));
        mvc.perform(get("/api/v1/units").with(owner()))
                .andExpect(jsonPath("$.data.length()").value(10))
                .andExpect(jsonPath("$.data[?(@.code == 'KG')].allowDecimal").value(true))
                .andExpect(jsonPath("$.data[?(@.code == 'PCS')].allowDecimal").value(false));
    }

    @Test
    void createsProductWithNormalisedMoneyAndLooksItUpBySkuAndBarcode() throws Exception {
        String body = mvc.perform(post("/api/v1/products").with(owner()).contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("Basmati Rice 1kg", "rice-bas-1", "8901234567890", pcs, "5", "130", "118", true)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.sku").value("RICE-BAS-1"))
                .andExpect(jsonPath("$.data.sellingPrice").value(118.0))
                .andExpect(jsonPath("$.data.taxableUnitPrice").value(112.38))
                .andExpect(jsonPath("$.data.unitCode").value("PCS"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.data.id");

        mvc.perform(get("/api/v1/products/sku/rice-bas-1").with(owner())).andExpect(jsonPath("$.data.id").value(id));
        mvc.perform(get("/api/v1/products/barcode/8901234567890").with(owner())).andExpect(jsonPath("$.data.id").value(id));
        mvc.perform(get("/api/v1/products/barcode/0000000000000").with(owner())).andExpect(status().isNotFound());
        assertThat(outboxTypes(id)).containsExactly("product.product-created");
        assertThat(lastOutbox(id).get("taxableUnitPrice").decimalValue()).isEqualByComparingTo("112.38");
        assertThat(lastOutbox(id).get("hsnCode").asText()).isEqualTo("1006");
    }

    @Test
    void rejectsInvalidGstMrpBreachesUnknownUnitsAndDuplicates() throws Exception {
        mvc.perform(post("/api/v1/products").with(owner()).contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("X", "X0", null, pcs, "5", null, "10.005", true)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("sellingPrice"));
        mvc.perform(post("/api/v1/products").with(owner()).contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("X", "X1", null, pcs, "13", null, "10", true)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("gstRate"));
        // 100 + 18% GST = 118 > MRP 110
        mvc.perform(post("/api/v1/products").with(owner()).contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("X", "X2", null, pcs, "18", "110", "100", false)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("sellingPrice"));
        mvc.perform(post("/api/v1/products").with(owner()).contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("X", "X3", null, UUID.randomUUID().toString(), "5", null, "10", true)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("unitId"));
        mvc.perform(post("/api/v1/products").with(owner()).contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("X", "X4", null, pcs, "5", null, "10", true).replace("\"1006\"", "\"10061\"")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("hsnCode"));
        mvc.perform(post("/api/v1/products").with(owner()).contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("X", "X5", null, pcs, "5", null, "10", true).replace("\"reorderLevel\":5", "\"reorderLevel\":2.5")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("reorderLevel"));
        mvc.perform(post("/api/v1/products").with(owner()).contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("Loose Sugar", "SUG-LOOSE", null, kg, "5", null, "45", true).replace("\"reorderLevel\":5", "\"reorderLevel\":2.5")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.allowDecimalQuantity").value(true));

        createProduct("Tea", "TEA-1", "11112222");
        mvc.perform(post("/api/v1/products").with(owner()).contentType(MediaType.APPLICATION_JSON)
                .content(productJson("Tea 2", "tea-1", null, pcs, "5", null, "10", true))).andExpect(status().isConflict());
        mvc.perform(post("/api/v1/products").with(owner()).contentType(MediaType.APPLICATION_JSON)
                .content(productJson("Tea 3", "TEA-3", "11112222", pcs, "5", null, "10", true))).andExpect(status().isConflict());
    }

    @Test
    void priceChangesAreAnnouncedSeparatelyFromOtherEdits() throws Exception {
        String id = createProduct("Sugar 1kg", "SUG-1", null);
        mvc.perform(put("/api/v1/products/" + id).with(owner()).contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("Sugar 1 kg pack", "SUG-1", null, pcs, "5", "60", "55", true)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.name").value("Sugar 1 kg pack"));
        mvc.perform(put("/api/v1/products/" + id).with(owner()).contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("Sugar 1 kg pack", "", null, pcs, "5", "60", "52", true)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.sellingPrice").value(52.0));
        assertThat(outboxTypes(id)).containsExactly("product.product-created", "product.product-updated",
                "product.product-updated", "product.price-changed");
        mvc.perform(put("/api/v1/products/" + id).with(owner()).contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("Sugar", "OTHER-SKU", null, pcs, "5", "60", "52", true)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("sku"));
    }

    @Test
    void archiveStatusSearchListFilteringAndSorting() throws Exception {
        String apple = createProduct("Apple Juice", "JUICE-A", null);
        String mango = createProduct("Mango Juice", "JUICE-M", "22223333");
        String guava = createProduct("Guava Juice", "JUICE-G", null);
        mvc.perform(put("/api/v1/products/" + mango).with(owner()).contentType(MediaType.APPLICATION_JSON)
                .content(productJson("Mango Juice", "JUICE-M", "22223333", pcs, "5", "60", "58", true)));

        mvc.perform(delete("/api/v1/products/" + apple).with(owner()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("ARCHIVED"));
        mvc.perform(patch("/api/v1/products/" + guava + "/status").with(owner()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"INACTIVE\"}")).andExpect(jsonPath("$.data.status").value("INACTIVE"));

        mvc.perform(get("/api/v1/products?q=juice&sort=sellingPrice,desc").with(owner()))
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value(mango));
        mvc.perform(get("/api/v1/products?status=ARCHIVED").with(owner()))
                .andExpect(jsonPath("$.data.items[0].id").value(apple));
        mvc.perform(get("/api/v1/products?sort=purchasePrice").with(owner())).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/products/search?q=juice").with(owner()))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(mango));
        mvc.perform(get("/api/v1/products/search?q=22223333").with(owner())).andExpect(jsonPath("$.data.total").value(1));
        mvc.perform(get("/api/v1/products/search?q=j").with(owner())).andExpect(status().isBadRequest());
        assertThat(outboxTypes(apple)).contains("product.status-changed");
    }

    @Test
    void categoryTreeBrandsAndUnitsEnforceTheirRules() throws Exception {
        String grocery = id(mvc.perform(post("/api/v1/categories").with(owner()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Grocery\"}")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String staples = category("Staples", grocery);
        String rice = category("Rice", staples);
        mvc.perform(get("/api/v1/categories/" + rice).with(owner())).andExpect(jsonPath("$.data.depth").value(3));
        mvc.perform(post("/api/v1/categories").with(owner()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Basmati\",\"parentId\":\"" + rice + "\"}")).andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/categories/" + grocery).with(owner()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Grocery\",\"parentId\":\"" + rice + "\"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/categories").with(owner()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"staples\",\"parentId\":\"" + grocery + "\"}")).andExpect(status().isConflict());
        mvc.perform(delete("/api/v1/categories/" + staples).with(owner())).andExpect(status().isConflict());

        String brand = id(mvc.perform(post("/api/v1/brands").with(owner()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"India Gate\"}")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        mvc.perform(post("/api/v1/brands").with(owner()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"india gate\"}")).andExpect(status().isConflict());
        String product = createProduct("Basmati", "BAS-5", null);
        mvc.perform(put("/api/v1/products/" + product).with(owner()).contentType(MediaType.APPLICATION_JSON)
                .content(productJson("Basmati", "BAS-5", null, pcs, "5", "60", "55", true)
                        .replace("\"hsnCode\"", "\"categoryId\":\"" + rice + "\",\"brandId\":\"" + brand + "\",\"hsnCode\"")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.categoryName").value("Rice"))
                .andExpect(jsonPath("$.data.brandName").value("India Gate"));
        mvc.perform(delete("/api/v1/categories/" + rice).with(owner())).andExpect(status().isConflict());
        mvc.perform(delete("/api/v1/brands/" + brand).with(owner())).andExpect(status().isConflict());
        mvc.perform(delete("/api/v1/units/" + pcs).with(owner())).andExpect(status().isConflict());
        mvc.perform(get("/api/v1/products?categoryId=" + rice).with(owner())).andExpect(jsonPath("$.data.total").value(1));

        mvc.perform(post("/api/v1/units").with(owner()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"pcs\",\"name\":\"Pieces again\"}")).andExpect(status().isConflict());
        mvc.perform(put("/api/v1/units/" + kg).with(owner()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"KG\",\"name\":\"Kilogram\",\"allowDecimal\":true}")).andExpect(status().isOk());
        String crate = id(mvc.perform(post("/api/v1/units").with(owner()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"crt\",\"name\":\"Crate\"}")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.code").value("CRT")).andReturn().getResponse().getContentAsString());
        mvc.perform(delete("/api/v1/units/" + crate).with(owner())).andExpect(jsonPath("$.data.status").value("ARCHIVED"));
        mvc.perform(get("/api/v1/units").with(owner())).andExpect(jsonPath("$.data[?(@.code == 'CRT')]").isEmpty());
    }

    @Test
    void cashiersReadButCannotChangeTheCatalogue() throws Exception {
        String id = createProduct("Salt", "SALT-1", null);
        var cashier = TestSupport.user(tenantId, "CASHIER");
        mvc.perform(get("/api/v1/products/" + id).with(cashier)).andExpect(status().isOk());
        mvc.perform(post("/api/v1/products").with(cashier).contentType(MediaType.APPLICATION_JSON)
                .content(productJson("X", "X9", null, pcs, "5", null, "10", true))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/products/" + id).with(cashier)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/brands").with(cashier).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"X\"}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/products")).andExpect(status().isUnauthorized());
    }

    @Test
    void tenantsNeverSeeEachOthersProducts() throws Exception {
        String id = createProduct("Ghee", "GHEE-1", "33334444");
        String other = UUID.randomUUID().toString();
        tenantListener.onMessage(new ConsumerRecord<>("t", 0, 0, other, TestSupport.tenantCreated(other)));
        var otherOwner = TestSupport.user(other, "SHOP_OWNER");
        mvc.perform(get("/api/v1/products/" + id).with(otherOwner)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/products/barcode/33334444").with(otherOwner)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/products/" + id).with(otherOwner)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/products").with(otherOwner)).andExpect(jsonPath("$.data.total").value(0));
        String otherPcs = JsonPath.<List<String>>read(mvc.perform(get("/api/v1/units").with(otherOwner)).andReturn()
                .getResponse().getContentAsString(), "$.data[?(@.code == 'PCS')].id").getFirst();
        mvc.perform(post("/api/v1/products").with(otherOwner).contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("Ghee", "GHEE-1", "33334444", otherPcs, "5", null, "10", true)))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/products").with(otherOwner).contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("Ghee", "GHEE-2", null, pcs, "5", null, "10", true)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("unitId"));
    }

    @Test
    void internalBatchReturnsSnapshotsForTheHeaderTenantOnly() throws Exception {
        String a = createProduct("Atta 5kg", "ATTA-5", null);
        String missing = UUID.randomUUID().toString();
        mvc.perform(post("/internal/v1/products/batch").with(TestSupport.service("internal.write")).header("X-Tenant-Id", tenantId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[\"" + a + "\",\"" + missing + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.products[0].productId").value(a))
                .andExpect(jsonPath("$.data.products[0].unitCode").value("PCS"))
                .andExpect(jsonPath("$.data.missing[0]").value(missing));
        mvc.perform(post("/internal/v1/products/batch").with(TestSupport.service("internal.write"))
                        .header("X-Tenant-Id", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[\"" + a + "\"]}"))
                .andExpect(jsonPath("$.data.products").isEmpty());
        mvc.perform(post("/internal/v1/products/batch").with(owner()).header("X-Tenant-Id", tenantId)
                .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[\"" + a + "\"]}")).andExpect(status().isForbidden());
    }

    private String category(String name, String parentId) throws Exception {
        return id(mvc.perform(post("/api/v1/categories").with(owner()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"" + name + "\",\"parentId\":\"" + parentId + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private static String id(String body) {
        return JsonPath.read(body, "$.data.id");
    }
}
