package com.smartbill.inventory.domain;

import com.smartbill.common.entity.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Stock of one batch (lot) with an optional expiry date. Batch quantities never exceed the shop's
 * on-hand stock; removals consume batches first-expiry-first-out.
 */
@Entity
@Table(name = "stock_batches")
public class StockBatch extends TenantEntity {

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "shop_id", length = 36, nullable = false, updatable = false)
    private UUID shopId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "product_id", length = 36, nullable = false, updatable = false)
    private UUID productId;

    @Column(name = "batch_no", length = 50, nullable = false, updatable = false)
    private String batchNo;

    @Column(name = "expiry_date")
    private LocalDate expiryDate;

    @Column(name = "quantity", precision = 14, scale = 3, nullable = false)
    private BigDecimal quantity;

    protected StockBatch() {
    }

    public StockBatch(UUID shopId, UUID productId, String batchNo, LocalDate expiryDate) {
        this.shopId = shopId;
        this.productId = productId;
        this.batchNo = batchNo;
        this.expiryDate = expiryDate;
        this.quantity = StockLevel.zero();
    }

    public void add(BigDecimal amount) {
        quantity = StockLevel.scaled(quantity.add(amount));
    }

    /** Takes up to {@code wanted} from this batch and returns how much was taken. */
    public BigDecimal take(BigDecimal wanted) {
        BigDecimal taken = wanted.min(quantity);
        quantity = StockLevel.scaled(quantity.subtract(taken));
        return taken;
    }

    public UUID getShopId() {
        return shopId;
    }

    public UUID getProductId() {
        return productId;
    }

    public String getBatchNo() {
        return batchNo;
    }

    public LocalDate getExpiryDate() {
        return expiryDate;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }
}
