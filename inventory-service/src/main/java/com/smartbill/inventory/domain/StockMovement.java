package com.smartbill.inventory.domain;

import com.smartbill.common.entity.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Append-only stock ledger entry: who changed how much of what, where, why and with which reference. */
@Entity
@Table(name = "stock_movements")
public class StockMovement extends TenantEntity {

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "shop_id", length = 36, nullable = false, updatable = false)
    private UUID shopId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "product_id", length = 36, nullable = false, updatable = false)
    private UUID productId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "movement_type", length = 20, nullable = false, updatable = false)
    private MovementType type;

    @Column(name = "quantity_change", precision = 14, scale = 3, nullable = false, updatable = false)
    private BigDecimal quantityChange;

    @Column(name = "balance_after", precision = 14, scale = 3, nullable = false, updatable = false)
    private BigDecimal balanceAfter;

    @Column(name = "batch_no", length = 50, updatable = false)
    private String batchNo;

    @Column(name = "expiry_date", updatable = false)
    private LocalDate expiryDate;

    @Column(name = "unit_cost", precision = 12, scale = 2, updatable = false)
    private BigDecimal unitCost;

    @Column(name = "reference_type", length = 32, updatable = false)
    private String referenceType;

    @Column(name = "reference_id", length = 100, updatable = false)
    private String referenceId;

    @Column(name = "reason", length = 32, updatable = false)
    private String reason;

    @Column(name = "note", length = 500, updatable = false)
    private String note;

    protected StockMovement() {
    }

    public StockMovement(UUID shopId, UUID productId, MovementType type, BigDecimal quantityChange,
                         BigDecimal balanceAfter, String batchNo, LocalDate expiryDate, BigDecimal unitCost,
                         String referenceType, String referenceId, String reason, String note) {
        this.shopId = shopId;
        this.productId = productId;
        this.type = type;
        this.quantityChange = quantityChange;
        this.balanceAfter = balanceAfter;
        this.batchNo = batchNo;
        this.expiryDate = expiryDate;
        this.unitCost = unitCost;
        this.referenceType = referenceType;
        this.referenceId = referenceId;
        this.reason = reason;
        this.note = note;
    }

    public UUID getShopId() {
        return shopId;
    }

    public UUID getProductId() {
        return productId;
    }

    public MovementType getType() {
        return type;
    }

    public BigDecimal getQuantityChange() {
        return quantityChange;
    }

    public BigDecimal getBalanceAfter() {
        return balanceAfter;
    }

    public String getBatchNo() {
        return batchNo;
    }

    public LocalDate getExpiryDate() {
        return expiryDate;
    }

    public BigDecimal getUnitCost() {
        return unitCost;
    }

    public String getReferenceType() {
        return referenceType;
    }

    public String getReferenceId() {
        return referenceId;
    }

    public String getReason() {
        return reason;
    }

    public String getNote() {
        return note;
    }
}
