package com.smartbill.product.domain;

import com.smartbill.common.entity.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * A sellable item of a tenant. Money is {@link BigDecimal} with two decimals; GST and cess rates are
 * percentages. SKU and barcode are unique within the tenant (SKUs are stored upper-case).
 */
@Entity
@Table(name = "products")
public class Product extends TenantEntity {

    @Column(name = "name", length = 200, nullable = false)
    private String name;

    @Column(name = "sku", length = 64, nullable = false)
    private String sku;

    @Column(name = "barcode", length = 64)
    private String barcode;

    @Column(name = "description", length = 1000)
    private String description;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "category_id", length = 36)
    private UUID categoryId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "brand_id", length = 36)
    private UUID brandId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "unit_id", length = 36, nullable = false)
    private UUID unitId;

    @Column(name = "hsn_code", length = 8)
    private String hsnCode;

    @Column(name = "gst_rate", precision = 5, scale = 2, nullable = false)
    private BigDecimal gstRate;

    @Column(name = "cess_rate", precision = 5, scale = 2, nullable = false)
    private BigDecimal cessRate;

    @Column(name = "mrp", precision = 12, scale = 2)
    private BigDecimal mrp;

    @Column(name = "purchase_price", precision = 12, scale = 2, nullable = false)
    private BigDecimal purchasePrice;

    @Column(name = "selling_price", precision = 12, scale = 2, nullable = false)
    private BigDecimal sellingPrice;

    @Column(name = "price_includes_tax", nullable = false)
    private boolean priceIncludesTax;

    @Column(name = "track_inventory", nullable = false)
    private boolean trackInventory;

    @Column(name = "reorder_level", precision = 12, scale = 3)
    private BigDecimal reorderLevel;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", length = 16, nullable = false)
    private ProductStatus status;

    protected Product() {
    }

    public Product(String sku) {
        this.sku = sku;
        this.status = ProductStatus.ACTIVE;
        this.cessRate = BigDecimal.ZERO;
        this.purchasePrice = BigDecimal.ZERO;
    }

    /** Replaces every editable attribute (validated by the service). SKU never changes. */
    public void apply(String name, String barcode, String description, UUID categoryId, UUID brandId, UUID unitId,
                      String hsnCode, BigDecimal gstRate, BigDecimal cessRate, BigDecimal mrp, BigDecimal purchasePrice,
                      BigDecimal sellingPrice, boolean priceIncludesTax, boolean trackInventory, BigDecimal reorderLevel) {
        this.name = name;
        this.barcode = barcode;
        this.description = description;
        this.categoryId = categoryId;
        this.brandId = brandId;
        this.unitId = unitId;
        this.hsnCode = hsnCode;
        this.gstRate = gstRate;
        this.cessRate = cessRate;
        this.mrp = mrp;
        this.purchasePrice = purchasePrice;
        this.sellingPrice = sellingPrice;
        this.priceIncludesTax = priceIncludesTax;
        this.trackInventory = trackInventory;
        this.reorderLevel = reorderLevel;
    }

    public void setStatus(ProductStatus status) {
        this.status = status;
    }

    public String getName() {
        return name;
    }

    public String getSku() {
        return sku;
    }

    public String getBarcode() {
        return barcode;
    }

    public String getDescription() {
        return description;
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public UUID getBrandId() {
        return brandId;
    }

    public UUID getUnitId() {
        return unitId;
    }

    public String getHsnCode() {
        return hsnCode;
    }

    public BigDecimal getGstRate() {
        return gstRate;
    }

    public BigDecimal getCessRate() {
        return cessRate;
    }

    public BigDecimal getMrp() {
        return mrp;
    }

    public BigDecimal getPurchasePrice() {
        return purchasePrice;
    }

    public BigDecimal getSellingPrice() {
        return sellingPrice;
    }

    public boolean isPriceIncludesTax() {
        return priceIncludesTax;
    }

    public boolean isTrackInventory() {
        return trackInventory;
    }

    public BigDecimal getReorderLevel() {
        return reorderLevel;
    }

    public ProductStatus getStatus() {
        return status;
    }
}
