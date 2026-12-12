package com.smartbill.inventory;

import com.smartbill.common.exception.BusinessException;
import com.smartbill.common.tenant.TenantContext;
import com.smartbill.common.tenant.TenantPrincipal;
import com.smartbill.inventory.service.InventoryMaintenanceJob;
import com.smartbill.inventory.service.InventoryService;
import com.smartbill.inventory.service.ReservationService;
import com.smartbill.inventory.web.dto.InventoryDtos;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The internal stock API used by the billing saga, including its concurrency guarantees. */
class ReservationIntegrationTest extends InventoryTestBase {

    @Autowired
    private ReservationService reservations;
    @Autowired
    private InventoryService inventory;
    @Autowired
    private InventoryMaintenanceJob maintenance;

    private String reserveBody(String key, String productId, String qty) {
        return """
                {"reservationKey":"%s","shopId":"%s","items":[{"productId":"%s","quantity":%s}]}""".formatted(key, shop1, productId, qty);
    }

    @Test
    void reserveIsAllOrNothingIdempotentAndCommitMovesStock() throws Exception {
        write("/api/v1/inventory/stock-in", stockIn(shop1, rice, "10", null, null));
        write("/api/v1/inventory/stock-in", stockIn(shop1, sugar, "1", null, null));

        String id = json(internal("/internal/v1/inventory/reserve", reserveBody("INV-1001", rice, "4"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("RESERVED"))).at("/data/id").asText();
        internal("/internal/v1/inventory/reserve", reserveBody("INV-1001", rice, "4"))
                .andExpect(jsonPath("$.data.id").value(id));
        internal("/internal/v1/inventory/reserve", reserveBody("INV-1001", rice, "5"))
                .andExpect(status().isUnprocessableEntity());
        assertThat(reserved(shop1, rice)).isEqualByComparingTo("4");
        mvc.perform(get("/api/v1/inventory/stock/" + rice).with(owner())).andExpect(jsonPath("$.data.totalAvailable").value(6.0));

        internal("/internal/v1/inventory/reserve", """
                {"reservationKey":"INV-1002","shopId":"%s","items":[{"productId":"%s","quantity":2},{"productId":"%s","quantity":5}]}"""
                .formatted(shop1, rice, sugar))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("INSUFFICIENT_STOCK"));
        assertThat(reserved(shop1, rice)).as("failed reservation reserved nothing").isEqualByComparingTo("4");

        internal("/internal/v1/inventory/commit", "{\"reservationId\":\"" + id + "\"}")
                .andExpect(jsonPath("$.data.status").value("COMMITTED"));
        internal("/internal/v1/inventory/commit", "{\"reservationId\":\"" + id + "\"}")
                .andExpect(jsonPath("$.data.status").value("COMMITTED"));
        assertThat(onHand(shop1, rice)).isEqualByComparingTo("6");
        assertThat(reserved(shop1, rice)).isEqualByComparingTo("0");
        internal("/internal/v1/inventory/release", "{\"reservationId\":\"" + id + "\"}").andExpect(status().isConflict());
        mvc.perform(get("/api/v1/inventory/history?type=SALE").with(owner())).andExpect(jsonPath("$.data.total").value(1));
        assertThat(outboxTypes()).contains("inventory.stock-reserved", "inventory.reservation-committed");
    }

    @Test
    void releaseAndExpiryReturnStockAndBlockLateCommits() throws Exception {
        write("/api/v1/inventory/stock-in", stockIn(shop1, rice, "5", null, null));
        String released = json(internal("/internal/v1/inventory/reserve", reserveBody("INV-2001", rice, "2"))).at("/data/id").asText();
        internal("/internal/v1/inventory/release", "{\"reservationId\":\"" + released + "\",\"reason\":\"Payment failed\"}")
                .andExpect(jsonPath("$.data.status").value("RELEASED"))
                .andExpect(jsonPath("$.data.closeReason").value("Payment failed"));
        internal("/internal/v1/inventory/release", "{\"reservationId\":\"" + released + "\"}").andExpect(status().isOk());
        internal("/internal/v1/inventory/commit", "{\"reservationId\":\"" + released + "\"}").andExpect(status().isConflict());

        String expiring = json(internal("/internal/v1/inventory/reserve", reserveBody("INV-2002", rice, "3"))).at("/data/id").asText();
        assertThat(reserved(shop1, rice)).isEqualByComparingTo("3");
        jdbc.update("update stock_reservations set expires_at = ? where id = ?",
                java.sql.Timestamp.from(java.time.Instant.now().minusSeconds(5)), expiring);
        assertThat(maintenance.expireReservations()).isGreaterThanOrEqualTo(1);
        assertThat(reserved(shop1, rice)).isEqualByComparingTo("0");
        mvc.perform(get("/internal/v1/inventory/reservations/" + expiring).with(serviceToken()).header("X-Tenant-Id", tenantId))
                .andExpect(jsonPath("$.data.status").value("EXPIRED"));
        internal("/internal/v1/inventory/commit", "{\"reservationId\":\"" + expiring + "\"}").andExpect(status().isConflict());
        mvc.perform(get("/internal/v1/inventory/reservations/" + expiring).with(serviceToken())
                .header("X-Tenant-Id", UUID.randomUUID().toString())).andExpect(status().isNotFound());
        mvc.perform(get("/internal/v1/inventory/reservations/" + expiring).with(owner())).andExpect(status().isForbidden());
    }

    @Test
    void purchaseStockInIsIdempotentPerPurchase() throws Exception {
        String body = """
                {"shopId":"%s","purchaseId":"PUR-77","items":[{"productId":"%s","quantity":12,"unitCost":38,"batchNo":"P77","expiryDate":"%s"}]}"""
                .formatted(shop1, rice, java.time.LocalDate.now().plusDays(120));
        internal("/internal/v1/inventory/purchase-stock-in", body).andExpect(status().isOk());
        internal("/internal/v1/inventory/purchase-stock-in", body).andExpect(jsonPath("$.data.movements.length()").value(1));
        assertThat(onHand(shop1, rice)).isEqualByComparingTo("12");
    }

    @Test
    void concurrentReservationsNeverOversell() throws Exception {
        write("/api/v1/inventory/stock-in", stockIn(shop1, rice, "10", null, null));
        int attempts = 20;
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < attempts; i++) {
            String key = "RACE-" + i;
            results.add(pool.submit(() -> {
                start.await();
                return TenantContext.callAs(TenantPrincipal.system(tenantId), () -> {
                    try {
                        reservations.reserve(new InventoryDtos.ReserveRequest(key, shop1,
                                List.of(new InventoryDtos.TransferLine(rice, BigDecimal.ONE)), null));
                        return true;
                    } catch (BusinessException e) {
                        return false;
                    }
                });
            }));
        }
        start.countDown();
        int ok = 0;
        for (Future<Boolean> result : results) {
            if (result.get(60, TimeUnit.SECONDS)) {
                ok++;
            }
        }
        pool.shutdown();
        assertThat(ok).isEqualTo(10);
        assertThat(reserved(shop1, rice)).isEqualByComparingTo("10");
        assertThat(onHand(shop1, rice)).isEqualByComparingTo("10");
    }

    @Test
    void concurrentStockOutsNeverDriveStockNegative() throws Exception {
        write("/api/v1/inventory/stock-in", stockIn(shop1, sugar, "10", null, null));
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < 15; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return TenantContext.callAs(TenantPrincipal.system(tenantId), () -> {
                    try {
                        inventory.stockOut(new InventoryDtos.StockOutRequest(shop1,
                                List.of(new InventoryDtos.IssueLine(sugar, BigDecimal.ONE, null)), "INTERNAL_USE", null));
                        return true;
                    } catch (BusinessException e) {
                        return false;
                    }
                });
            }));
        }
        start.countDown();
        int ok = 0;
        for (Future<Boolean> result : results) {
            if (result.get(60, TimeUnit.SECONDS)) {
                ok++;
            }
        }
        pool.shutdown();
        assertThat(ok).isEqualTo(10);
        assertThat(onHand(shop1, sugar)).isEqualByComparingTo("0");
        assertThat(jdbc.queryForObject("select count(*) from stock_movements where tenant_id = ? and movement_type = 'STOCK_OUT'",
                Integer.class, tenantId)).isEqualTo(10);
    }
}
