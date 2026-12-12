package com.smartbill.inventory.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Events produced and consumed by the inventory service. */
public final class InventoryEvents {

    public static final String STOCK_CHANGED = "inventory.stock-changed";
    public static final String LOW_STOCK = "inventory.low-stock";
    public static final String RESERVED = "inventory.stock-reserved";
    public static final String COMMITTED = "inventory.reservation-committed";
    public static final String RELEASED = "inventory.reservation-released";
    public static final String EXPIRED = "inventory.reservation-expired";

    /** Consumed. */
    public static final String PRODUCT_CREATED = "product.product-created";
    public static final String PRODUCT_UPDATED = "product.product-updated";
    public static final String PRODUCT_PRICE_CHANGED = "product.price-changed";
    public static final String PRODUCT_STATUS_CHANGED = "product.status-changed";
    public static final String SHOP_CREATED = "tenant.shop-created";
    public static final String SHOP_UPDATED = "tenant.shop-updated";

    private InventoryEvents() {
    }

    public record StockChanged(String shopId, String productId, String movementType, BigDecimal quantityChange,
                               BigDecimal onHand, BigDecimal reserved, BigDecimal available, String referenceType,
                               String referenceId, Instant changedAt) {
    }

    /** Emitted when available stock falls to or below the reorder level (once per crossing). */
    public record LowStock(String shopId, String productId, String sku, String productName, BigDecimal available,
                           BigDecimal reorderLevel, Instant detectedAt) {
    }

    public record ReservationLine(String productId, BigDecimal quantity) {
    }

    public record ReservationChanged(String reservationId, String reservationKey, String shopId, String status,
                                     List<ReservationLine> items, String reason, Instant changedAt) {
    }

    /** Subset of the product service's ProductSnapshot that inventory uses. */
    public record ProductSnapshot(String productId, String tenantId, String name, String sku, String unitCode,
                                  boolean allowDecimalQuantity, boolean trackInventory, BigDecimal reorderLevel,
                                  String status) {
    }

    public record ShopChanged(String shopId, String tenantId, String name, String code, boolean active) {
    }
}
