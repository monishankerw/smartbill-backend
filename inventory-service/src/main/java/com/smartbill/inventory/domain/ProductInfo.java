package com.smartbill.inventory.domain;

import com.smartbill.common.entity.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

/** Read model of products (from {@code smartbill.product.products}): what stock rules need. */
@Entity
@Table(name = "product_info")
public class ProductInfo extends TenantEntity {

    @Column(name = "sku", length = 64, nullable = false)
    private String sku;

    @Column(name = "name", length = 200, nullable = false)
    private String name;

    @Column(name = "unit_code", length = 10)
    private String unitCode;

    @Column(name = "allow_decimal", nullable = false)
    private boolean allowDecimal;

    @Column(name = "track_inventory", nullable = false)
    private boolean trackInventory;

    @Column(name = "reorder_level", precision = 14, scale = 3)
    private BigDecimal reorderLevel;

    @Column(name = "status", length = 16, nullable = false)
    private String status;

    protected ProductInfo() {
    }

    public ProductInfo(UUID productId) {
        assignId(productId);
    }

    public void apply(String sku, String name, String unitCode, boolean allowDecimal, boolean trackInventory,
                      BigDecimal reorderLevel, String status) {
        this.sku = sku;
        this.name = name;
        this.unitCode = unitCode;
        this.allowDecimal = allowDecimal;
        this.trackInventory = trackInventory;
        this.reorderLevel = reorderLevel == null ? null : StockLevel.scaled(reorderLevel);
        this.status = status;
    }

    public boolean isArchived() {
        return "ARCHIVED".equals(status);
    }

    public String getSku() {
        return sku;
    }

    public String getName() {
        return name;
    }

    public String getUnitCode() {
        return unitCode;
    }

    public boolean isAllowDecimal() {
        return allowDecimal;
    }

    public boolean isTrackInventory() {
        return trackInventory;
    }

    public BigDecimal getReorderLevel() {
        return reorderLevel;
    }

    public String getStatus() {
        return status;
    }
}
