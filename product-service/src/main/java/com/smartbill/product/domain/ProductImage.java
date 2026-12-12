package com.smartbill.product.domain;

import com.smartbill.common.entity.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

/** Metadata of a product picture; the bytes live in {@link com.smartbill.product.storage.ImageStorage}. */
@Entity
@Table(name = "product_images")
public class ProductImage extends TenantEntity {

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "product_id", length = 36, nullable = false, updatable = false)
    private UUID productId;

    @Column(name = "file_name", length = 255, nullable = false, updatable = false)
    private String fileName;

    @Column(name = "content_type", length = 32, nullable = false, updatable = false)
    private String contentType;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private long sizeBytes;

    @Column(name = "storage_key", length = 255, nullable = false, updatable = false)
    private String storageKey;

    protected ProductImage() {
    }

    public ProductImage(UUID id, UUID productId, String fileName, String contentType, long sizeBytes, String storageKey) {
        assignStorageId(id);
        this.productId = productId;
        this.fileName = fileName;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.storageKey = storageKey;
    }

    private void assignStorageId(UUID id) {
        super.assignId(id);
    }

    public UUID getProductId() {
        return productId;
    }

    public String getFileName() {
        return fileName;
    }

    public String getContentType() {
        return contentType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public String getStorageKey() {
        return storageKey;
    }
}
