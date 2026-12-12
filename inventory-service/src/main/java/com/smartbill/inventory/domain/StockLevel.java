package com.smartbill.inventory.domain;

import com.smartbill.common.entity.TenantEntity;
import com.smartbill.common.exception.BusinessException;
import com.smartbill.common.exception.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

/**
 * Quantity of one product in one shop. {@code available = onHand - reserved}; neither may go below
 * zero. Every change is made under a row lock and recorded as a {@link StockMovement}.
 */
@Entity
@Table(name = "stock_levels")
public class StockLevel extends TenantEntity {

    public static final int QTY_SCALE = 3;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "shop_id", length = 36, nullable = false, updatable = false)
    private UUID shopId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "product_id", length = 36, nullable = false, updatable = false)
    private UUID productId;

    @Column(name = "on_hand", precision = 14, scale = 3, nullable = false)
    private BigDecimal onHand;

    @Column(name = "reserved", precision = 14, scale = 3, nullable = false)
    private BigDecimal reserved;

    /** Weighted average unit cost of the stock on hand; null until a costed receipt. */
    @Column(name = "avg_cost", precision = 12, scale = 2)
    private BigDecimal avgCost;

    @Column(name = "last_movement_at")
    private Instant lastMovementAt;

    protected StockLevel() {
    }

    public StockLevel(UUID shopId, UUID productId) {
        this.shopId = shopId;
        this.productId = productId;
        this.onHand = zero();
        this.reserved = zero();
    }

    public BigDecimal available() {
        return onHand.subtract(reserved);
    }

    public void increase(BigDecimal quantity, BigDecimal unitCost, Instant now) {
        if (unitCost != null) {
            BigDecimal currentValue = avgCost == null ? BigDecimal.ZERO : avgCost.multiply(onHand);
            BigDecimal newQuantity = onHand.add(quantity);
            avgCost = currentValue.add(unitCost.multiply(quantity)).divide(newQuantity, 2, RoundingMode.HALF_UP);
        }
        onHand = scaled(onHand.add(quantity));
        lastMovementAt = now;
    }

    /** Removes unreserved stock (stock-out, damage, transfer, adjustment). */
    public void decreaseAvailable(BigDecimal quantity, Instant now) {
        if (available().compareTo(quantity) < 0) {
            throw insufficient(quantity);
        }
        onHand = scaled(onHand.subtract(quantity));
        lastMovementAt = now;
    }

    public void reserve(BigDecimal quantity) {
        if (available().compareTo(quantity) < 0) {
            throw insufficient(quantity);
        }
        reserved = scaled(reserved.add(quantity));
    }

    public void releaseReservation(BigDecimal quantity) {
        reserved = scaled(reserved.subtract(quantity).max(BigDecimal.ZERO));
    }

    /** Turns reserved stock into a sale: both on-hand and reserved go down. */
    public void commitReservation(BigDecimal quantity, Instant now) {
        if (reserved.compareTo(quantity) < 0 || onHand.compareTo(quantity) < 0) {
            throw new IllegalStateException("Reservation exceeds reserved stock");
        }
        reserved = scaled(reserved.subtract(quantity));
        onHand = scaled(onHand.subtract(quantity));
        lastMovementAt = now;
    }

    private BusinessException insufficient(BigDecimal quantity) {
        return new BusinessException(ErrorCode.INSUFFICIENT_STOCK, "Only " + available().stripTrailingZeros().toPlainString()
                + " available, " + quantity.stripTrailingZeros().toPlainString() + " requested");
    }

    static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(QTY_SCALE);
    }

    static BigDecimal scaled(BigDecimal value) {
        return value.setScale(QTY_SCALE, RoundingMode.HALF_UP);
    }

    public UUID getShopId() {
        return shopId;
    }

    public UUID getProductId() {
        return productId;
    }

    public BigDecimal getOnHand() {
        return onHand;
    }

    public BigDecimal getReserved() {
        return reserved;
    }

    public BigDecimal getAvgCost() {
        return avgCost;
    }

    public Instant getLastMovementAt() {
        return lastMovementAt;
    }
}
