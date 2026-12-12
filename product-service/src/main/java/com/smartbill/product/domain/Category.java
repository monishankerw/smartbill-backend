package com.smartbill.product.domain;

import com.smartbill.common.entity.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

/** Product category; categories form a tree up to {@value #MAX_DEPTH} levels (e.g. Grocery › Staples › Rice). */
@Entity
@Table(name = "categories")
public class Category extends TenantEntity {

    public static final int MAX_DEPTH = 3;

    @Column(name = "name", length = 100, nullable = false)
    private String name;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "parent_id", length = 36)
    private UUID parentId;

    @Column(name = "description", length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", length = 16, nullable = false)
    private CatalogStatus status;

    protected Category() {
    }

    public Category(String name, UUID parentId, String description) {
        this.name = name;
        this.parentId = parentId;
        this.description = description;
        this.status = CatalogStatus.ACTIVE;
    }

    public void update(String name, UUID parentId, String description) {
        this.name = name;
        this.parentId = parentId;
        this.description = description;
    }

    public void archive() {
        status = CatalogStatus.ARCHIVED;
    }

    public boolean isActive() {
        return status == CatalogStatus.ACTIVE;
    }

    public String getName() {
        return name;
    }

    public UUID getParentId() {
        return parentId;
    }

    public String getDescription() {
        return description;
    }

    public CatalogStatus getStatus() {
        return status;
    }
}
