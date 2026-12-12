package com.smartbill.inventory.domain;

import com.smartbill.common.entity.TenantEntity;
import com.smartbill.common.exception.BusinessException;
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

/** Movement of stock between two shops of the same tenant. */
@Entity
@Table(name = "stock_transfers")
public class StockTransfer extends TenantEntity {

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "from_shop_id", length = 36, nullable = false, updatable = false)
    private UUID fromShopId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "to_shop_id", length = 36, nullable = false, updatable = false)
    private UUID toShopId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", length = 16, nullable = false)
    private TransferStatus status;

    @Column(name = "note", length = 500)
    private String note;

    @Column(name = "dispatched_at")
    private Instant dispatchedAt;

    @Column(name = "received_at")
    private Instant receivedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancel_reason", length = 255)
    private String cancelReason;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "stock_transfer_items", joinColumns = @JoinColumn(name = "transfer_id"))
    @OrderColumn(name = "line_no")
    private List<QuantityLine> items = new ArrayList<>();

    protected StockTransfer() {
    }

    public StockTransfer(UUID fromShopId, UUID toShopId, List<QuantityLine> items, String note) {
        this.fromShopId = fromShopId;
        this.toShopId = toShopId;
        this.items.addAll(items);
        this.note = note;
        this.status = TransferStatus.REQUESTED;
    }

    public void markDispatched(Instant now) {
        require(TransferStatus.REQUESTED, "dispatched");
        status = TransferStatus.IN_TRANSIT;
        dispatchedAt = now;
    }

    public void markReceived(Instant now) {
        require(TransferStatus.IN_TRANSIT, "received");
        status = TransferStatus.RECEIVED;
        receivedAt = now;
    }

    public void markCancelled(String reason, Instant now) {
        if (status != TransferStatus.REQUESTED && status != TransferStatus.IN_TRANSIT) {
            throw new BusinessException("A " + status + " transfer cannot be cancelled");
        }
        status = TransferStatus.CANCELLED;
        cancelledAt = now;
        cancelReason = reason;
    }

    private void require(TransferStatus expected, String action) {
        if (status != expected) {
            throw new BusinessException("Only a " + expected + " transfer can be " + action + " (it is " + status + ")");
        }
    }

    public UUID getFromShopId() {
        return fromShopId;
    }

    public UUID getToShopId() {
        return toShopId;
    }

    public TransferStatus getStatus() {
        return status;
    }

    public String getNote() {
        return note;
    }

    public Instant getDispatchedAt() {
        return dispatchedAt;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    public List<QuantityLine> getItems() {
        return items;
    }
}
