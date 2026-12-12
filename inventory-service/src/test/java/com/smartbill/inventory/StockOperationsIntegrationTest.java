package com.smartbill.inventory;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StockOperationsIntegrationTest extends InventoryTestBase {

    @Test
    void openingStockIsOnceOnlyAndRequestsAreIdempotent() throws Exception {
        String body = """
                {"shopId":"%s","items":[{"productId":"%s","quantity":20,"unitCost":40}]}""".formatted(shop1, rice);
        mvc.perform(post("/api/v1/inventory/opening-stock").with(owner()).header("Idempotency-Key", "open-key-0001")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "false"))
                .andExpect(jsonPath("$.data.stock[0].onHand").value(20.0))
                .andExpect(jsonPath("$.data.stock[0].avgCost").value(40.0));
        mvc.perform(post("/api/v1/inventory/opening-stock").with(owner()).header("Idempotency-Key", "open-key-0001")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"));
        assertThat(onHand(shop1, rice)).isEqualByComparingTo("20");
        mvc.perform(post("/api/v1/inventory/opening-stock").with(owner()).header("Idempotency-Key", "open-key-0001")
                        .contentType(MediaType.APPLICATION_JSON).content(body.replace("20", "25")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("IDEMPOTENCY_KEY_REUSED"));
        mvc.perform(post("/api/v1/inventory/opening-stock").with(owner()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        write("/api/v1/inventory/opening-stock", body).andExpect(status().isConflict());

        write("/api/v1/inventory/stock-in", """
                {"shopId":"%s","items":[{"productId":"%s","quantity":10,"unitCost":46}]}""".formatted(shop1, rice))
                .andExpect(jsonPath("$.data.stock[0].avgCost").value(42.0))
                .andExpect(jsonPath("$.data.stock[0].stockValue").value(1260.0));
    }

    @Test
    void stockOutConsumesBatchesFirstExpiryFirstAndNeverGoesNegative() throws Exception {
        LocalDate today = LocalDate.now();
        write("/api/v1/inventory/stock-in", stockIn(shop1, rice, "5", "B-LATE", today.plusDays(40).toString()));
        write("/api/v1/inventory/stock-in", stockIn(shop1, rice, "5", "B-SOON", today.plusDays(10).toString()));
        write("/api/v1/inventory/stock-in", stockIn(shop1, rice, "3", null, null));

        JsonNode out = json(write("/api/v1/inventory/stock-out", """
                {"shopId":"%s","items":[{"productId":"%s","quantity":7}],"reason":"INTERNAL_USE"}""".formatted(shop1, rice))
                .andExpect(status().isCreated()));
        assertThat(out.at("/data/movements/0/batchNo").asText()).isEqualTo("B-SOON");
        assertThat(out.at("/data/movements/0/quantityChange").decimalValue()).isEqualByComparingTo("-5");
        assertThat(out.at("/data/movements/1/batchNo").asText()).isEqualTo("B-LATE");
        assertThat(out.at("/data/movements/1/quantityChange").decimalValue()).isEqualByComparingTo("-2");
        assertThat(out.at("/data/movements/1/balanceAfter").decimalValue()).isEqualByComparingTo("6");
        assertThat(onHand(shop1, rice)).isEqualByComparingTo("6");

        write("/api/v1/inventory/stock-out", """
                {"shopId":"%s","items":[{"productId":"%s","quantity":7}],"reason":"OTHER"}""".formatted(shop1, rice))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("INSUFFICIENT_STOCK"));
        write("/api/v1/inventory/stock-out", """
                {"shopId":"%s","items":[{"productId":"%s","quantity":4,"batchNo":"B-LATE"}],"reason":"OTHER"}""".formatted(shop1, rice))
                .andExpect(status().isConflict());
        assertThat(onHand(shop1, rice)).isEqualByComparingTo("6");
    }

    @Test
    void quantitiesFollowTheUnitAndProductRules() throws Exception {
        write("/api/v1/inventory/stock-in", stockIn(shop1, rice, "1.5", null, null))
                .andExpect(status().isBadRequest());
        write("/api/v1/inventory/stock-in", stockIn(shop1, sugar, "1.25", null, null))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.stock[0].onHand").value(1.25));
        write("/api/v1/inventory/stock-in", stockIn(shop1, service, "1", null, null))
                .andExpect(status().isUnprocessableEntity());
        write("/api/v1/inventory/stock-in", stockIn(shop1, retired, "1", null, null))
                .andExpect(status().isUnprocessableEntity());
        write("/api/v1/inventory/stock-in", stockIn(shop1, UUID.randomUUID().toString(), "1", null, null))
                .andExpect(status().isUnprocessableEntity());
        write("/api/v1/inventory/stock-in", stockIn(UUID.randomUUID().toString(), rice, "1", null, null))
                .andExpect(status().isBadRequest());
        shopEvent(shop2, "BR01", false);
        write("/api/v1/inventory/stock-in", stockIn(shop2, rice, "1", null, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("The shop is inactive"));
    }

    @Test
    void adjustmentsDamageLowStockAndHistory() throws Exception {
        write("/api/v1/inventory/stock-in", stockIn(shop1, rice, "12", null, null));
        write("/api/v1/inventory/adjustments", """
                {"shopId":"%s","reason":"COUNT_CORRECTION","items":[{"productId":"%s","countedQuantity":9}]}""".formatted(shop1, rice))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.movements[0].quantityChange").value(-3.0));
        write("/api/v1/inventory/adjustments", """
                {"shopId":"%s","reason":"FOUND","items":[{"productId":"%s","quantityChange":1}]}""".formatted(shop1, rice))
                .andExpect(jsonPath("$.data.stock[0].onHand").value(10.0));
        write("/api/v1/inventory/adjustments", """
                {"shopId":"%s","reason":"OTHER","items":[{"productId":"%s","quantityChange":1,"countedQuantity":2}]}""".formatted(shop1, rice))
                .andExpect(status().isBadRequest());

        write("/api/v1/inventory/damaged-stock", """
                {"shopId":"%s","productId":"%s","quantity":5,"reason":"WATER","note":"Roof leak"}""".formatted(shop1, rice))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.stock[0].lowStock").value(true));
        mvc.perform(get("/api/v1/inventory/damaged-stock").with(owner()))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].reason").value("WATER"));
        mvc.perform(get("/api/v1/inventory/low-stock").with(owner()))
                .andExpect(jsonPath("$.data.items[0].productId").value(rice))
                .andExpect(jsonPath("$.data.items[0].available").value(5.0));
        assertThat(outboxTypes()).containsOnlyOnce("inventory.low-stock");

        mvc.perform(get("/api/v1/inventory/history?productId=" + rice).with(owner()))
                .andExpect(jsonPath("$.data.total").value(4));
        mvc.perform(get("/api/v1/inventory/history?type=ADJUSTMENT&fromDate=" + LocalDate.now().minusDays(1)).with(owner()))
                .andExpect(jsonPath("$.data.total").value(2));
        mvc.perform(get("/api/v1/inventory/history?type=NOPE").with(owner())).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/inventory/stock/" + rice).with(owner()))
                .andExpect(jsonPath("$.data.totalOnHand").value(5.0))
                .andExpect(jsonPath("$.data.shops.length()").value(1));
    }

    @Test
    void batchesExpiringAndExpiredStock() throws Exception {
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));
        write("/api/v1/inventory/stock-in", stockIn(shop1, sugar, "2", "S-OLD", today.minusDays(2).toString()));
        write("/api/v1/inventory/stock-in", stockIn(shop1, sugar, "3", "S-SOON", today.plusDays(5).toString()));
        write("/api/v1/inventory/stock-in", stockIn(shop1, sugar, "4", "S-FAR", today.plusDays(200).toString()));
        mvc.perform(get("/api/v1/inventory/batches?productId=" + sugar).with(owner()))
                .andExpect(jsonPath("$.data.total").value(3));
        mvc.perform(get("/api/v1/inventory/expiring-stock?days=30").with(owner()))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].batchNo").value("S-SOON"))
                .andExpect(jsonPath("$.data.items[0].daysToExpiry").value(5));
        mvc.perform(get("/api/v1/inventory/expired-stock").with(owner()))
                .andExpect(jsonPath("$.data.items[0].batchNo").value("S-OLD"));
        write("/api/v1/inventory/stock-in", stockIn(shop1, sugar, "1", "S-FAR", today.plusDays(201).toString()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void transfersMoveBatchesAndCanBeCancelledOrPartlyReceived() throws Exception {
        write("/api/v1/inventory/stock-in", stockIn(shop1, rice, "6", "R-1", LocalDate.now().plusDays(90).toString()));
        write("/api/v1/inventory/stock-in", stockIn(shop1, rice, "4", null, null));
        String transfer = json(write("/api/v1/inventory/transfers", """
                {"fromShopId":"%s","toShopId":"%s","items":[{"productId":"%s","quantity":8}]}""".formatted(shop1, shop2, rice))
                .andExpect(status().isCreated())).at("/data/id").asText();
        assertThat(onHand(shop1, rice)).as("nothing moves before dispatch").isEqualByComparingTo("10");

        mvc.perform(post("/api/v1/inventory/transfers/" + transfer + "/dispatch").with(owner()))
                .andExpect(jsonPath("$.data.status").value("IN_TRANSIT"));
        assertThat(onHand(shop1, rice)).isEqualByComparingTo("2");
        mvc.perform(post("/api/v1/inventory/transfers/" + transfer + "/receive").with(user("MANAGER", List.of(shop1))))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/inventory/transfers/" + transfer + "/receive").with(owner())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":\"" + rice + "\",\"quantity\":7}],\"note\":\"1 bag torn\"}"))
                .andExpect(jsonPath("$.data.status").value("RECEIVED"))
                .andExpect(jsonPath("$.data.items[0].receivedQuantity").value(7.0));
        assertThat(onHand(shop2, rice)).isEqualByComparingTo("7");
        assertThat(jdbc.queryForObject("select quantity from stock_batches where tenant_id = ? and shop_id = ? and batch_no = 'R-1'",
                BigDecimal.class, tenantId, shop2)).isEqualByComparingTo("6");
        mvc.perform(post("/api/v1/inventory/transfers/" + transfer + "/receive").with(owner()))
                .andExpect(status().isOk());
        assertThat(onHand(shop2, rice)).as("receiving twice changes nothing").isEqualByComparingTo("7");
        mvc.perform(post("/api/v1/inventory/transfers/" + transfer + "/cancel").with(owner()))
                .andExpect(status().isUnprocessableEntity());

        String second = json(write("/api/v1/inventory/transfers", """
                {"fromShopId":"%s","toShopId":"%s","items":[{"productId":"%s","quantity":2}]}""".formatted(shop1, shop2, rice)))
                .at("/data/id").asText();
        mvc.perform(post("/api/v1/inventory/transfers/" + second + "/dispatch").with(owner()));
        assertThat(onHand(shop1, rice)).isEqualByComparingTo("0");
        mvc.perform(post("/api/v1/inventory/transfers/" + second + "/cancel").with(owner())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Van broke down\"}"))
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
        assertThat(onHand(shop1, rice)).as("cancelled in transit: stock returns").isEqualByComparingTo("2");
        mvc.perform(get("/api/v1/inventory/transfers?status=CANCELLED").with(owner())).andExpect(jsonPath("$.data.total").value(1));
        write("/api/v1/inventory/transfers", """
                {"fromShopId":"%s","toShopId":"%s","items":[{"productId":"%s","quantity":1}]}""".formatted(shop1, shop1, rice))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shopAccessPermissionsAndTenantIsolation() throws Exception {
        write("/api/v1/inventory/stock-in", stockIn(shop2, rice, "3", null, null));
        var managerOfShop1 = user("MANAGER", List.of(shop1));
        mvc.perform(get("/api/v1/inventory/stock").with(managerOfShop1)).andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get("/api/v1/inventory/stock?shopId=" + shop2).with(managerOfShop1)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/inventory/stock-in").with(managerOfShop1).header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content(stockIn(shop2, rice, "1", null, null)))
                .andExpect(status().isForbidden());
        var cashier = user("CASHIER", List.of(shop2));
        mvc.perform(get("/api/v1/inventory/stock").with(cashier)).andExpect(jsonPath("$.data.total").value(1));
        mvc.perform(post("/api/v1/inventory/stock-in").with(cashier).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content(stockIn(shop2, rice, "1", null, null))).andExpect(status().isForbidden());

        String myTenant = tenantId;
        String myRice = rice;
        String myShop = shop2;
        setUpTenant();
        mvc.perform(get("/api/v1/inventory/stock/" + myRice).with(owner())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/inventory/stock?shopId=" + myShop).with(owner())).andExpect(jsonPath("$.data.total").value(0));
        write("/api/v1/inventory/stock-out", """
                {"shopId":"%s","items":[{"productId":"%s","quantity":1}],"reason":"OTHER"}""".formatted(myShop, myRice))
                .andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("select count(*) from stock_levels where tenant_id = ?", Integer.class, myTenant)).isEqualTo(1);
        mvc.perform(get("/api/v1/inventory/stock").with(owner())).andExpect(jsonPath("$.data.total").value(0));
    }
}
