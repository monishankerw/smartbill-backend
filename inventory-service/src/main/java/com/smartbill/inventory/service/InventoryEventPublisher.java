package com.smartbill.inventory.service;

import com.smartbill.common.outbox.OutboxEventPublisher;
import com.smartbill.common.util.DateTimeUtils;
import com.smartbill.inventory.config.InventoryProperties;
import com.smartbill.inventory.domain.ProductInfo;
import com.smartbill.inventory.domain.Reservation;
import com.smartbill.inventory.domain.StockLevel;
import com.smartbill.inventory.events.InventoryEvents;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/** Outbox writes for stock events (key: product ID, so one product's events stay ordered) and reservation events (key: reservation ID). */
@Component
public class InventoryEventPublisher {

    private final OutboxEventPublisher outbox;
    private final InventoryProperties properties;

    public InventoryEventPublisher(OutboxEventPublisher outbox, InventoryProperties properties) {
        this.outbox = outbox;
        this.properties = properties;
    }

    public void stockChanged(StockLevel level, String movementType, BigDecimal change, String referenceType,
                             String referenceId) {
        outbox.publish(properties.getTopics().getStock(), "stock", level.getProductId().toString(),
                InventoryEvents.STOCK_CHANGED, 1, level.getTenantId(),
                new InventoryEvents.StockChanged(level.getShopId().toString(), level.getProductId().toString(),
                        movementType, change, level.getOnHand(), level.getReserved(), level.available(), referenceType,
                        referenceId, DateTimeUtils.nowUtc()));
    }

    public void lowStock(StockLevel level, ProductInfo product) {
        outbox.publish(properties.getTopics().getStock(), "stock", level.getProductId().toString(),
                InventoryEvents.LOW_STOCK, 1, level.getTenantId(),
                new InventoryEvents.LowStock(level.getShopId().toString(), level.getProductId().toString(),
                        product.getSku(), product.getName(), level.available(), product.getReorderLevel(),
                        DateTimeUtils.nowUtc()));
    }

    public void reservation(Reservation reservation, String eventType) {
        String id = reservation.ensureId().toString();
        outbox.publish(properties.getTopics().getReservations(), "reservation", id, eventType, 1, reservation.getTenantId(),
                new InventoryEvents.ReservationChanged(id, reservation.getReservationKey(),
                        reservation.getShopId().toString(), reservation.getStatus().name(),
                        reservation.getItems().stream().map(line -> new InventoryEvents.ReservationLine(
                                line.getProductId().toString(), line.getQuantity())).toList(),
                        reservation.getCloseReason(), DateTimeUtils.nowUtc()));
    }
}
