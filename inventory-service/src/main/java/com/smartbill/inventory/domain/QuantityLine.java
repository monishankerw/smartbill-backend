package com.smartbill.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.util.UUID;

/** A product and quantity inside a transfer or reservation. */
@Embeddable
public class QuantityLine {

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "product_id", length = 36, nullable = false)
    private UUID productId;

    @Column(name = "quantity", precision = 14, scale = 3, nullable = false)
    private BigDecimal quantity;

    /** Transfers only: quantity that arrived (may be less than dispatched). */
    @Column(name = "received_quantity", precision = 14, scale = 3)
    private BigDecimal receivedQuantity;

    protected QuantityLine() {
    }

    public QuantityLine(UUID productId, BigDecimal quantity) {
        this.productId = productId;
        this.quantity = StockLevel.scaled(quantity);
    }

    public void setReceivedQuantity(BigDecimal receivedQuantity) {
        this.receivedQuantity = StockLevel.scaled(receivedQuantity);
    }

    public UUID getProductId() {
        return productId;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public BigDecimal getReceivedQuantity() {
        return receivedQuantity;
    }
}
