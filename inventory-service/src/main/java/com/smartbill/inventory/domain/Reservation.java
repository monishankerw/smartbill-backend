package com.smartbill.inventory.domain;

import com.smartbill.common.entity.TenantEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Stock held for a pending sale (the billing saga). {@code reservationKey} is the caller's
 * idempotency key (e.g. the invoice ID): reserving twice with the same key returns the first result.
 */
@Entity
@Table(name = "stock_reservations")
public class Reservation extends TenantEntity {

    @Column(name = "reservation_key", length = 100, nullable = false, updatable = false)
    private String reservationKey;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "shop_id", length = 36, nullable = false, updatable = false)
    private UUID shopId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", length = 16, nullable = false)
    private ReservationStatus status;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "close_reason", length = 255)
    private String closeReason;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "stock_reservation_items", joinColumns = @JoinColumn(name = "reservation_id"))
    @OrderColumn(name = "line_no")
    private List<QuantityLine> items = new ArrayList<>();

    protected Reservation() {
    }

    public Reservation(String reservationKey, UUID shopId, List<QuantityLine> items, Instant expiresAt) {
        this.reservationKey = reservationKey;
        this.shopId = shopId;
        this.items.addAll(items);
        this.expiresAt = expiresAt;
        this.status = ReservationStatus.RESERVED;
    }

    public void close(ReservationStatus newStatus, String reason, Instant now) {
        status = newStatus;
        closedAt = now;
        closeReason = reason;
    }

    public String getReservationKey() {
        return reservationKey;
    }

    public UUID getShopId() {
        return shopId;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public String getCloseReason() {
        return closeReason;
    }

    public List<QuantityLine> getItems() {
        return items;
    }
}
