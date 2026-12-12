package com.smartbill.product.domain;

import com.smartbill.common.entity.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Unit of measure (PCS, KG, L…). {@code allowDecimal} decides whether quantities such as 1.250 kg
 * are allowed when selling or stocking products in this unit.
 */
@Entity
@Table(name = "units")
public class Unit extends TenantEntity {

    @Column(name = "code", length = 10, nullable = false)
    private String code;

    @Column(name = "name", length = 50, nullable = false)
    private String name;

    @Column(name = "allow_decimal", nullable = false)
    private boolean allowDecimal;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", length = 16, nullable = false)
    private CatalogStatus status;

    protected Unit() {
    }

    public Unit(String code, String name, boolean allowDecimal) {
        this.code = code;
        this.name = name;
        this.allowDecimal = allowDecimal;
        this.status = CatalogStatus.ACTIVE;
    }

    public void update(String code, String name, boolean allowDecimal) {
        this.code = code;
        this.name = name;
        this.allowDecimal = allowDecimal;
    }

    public void archive() {
        status = CatalogStatus.ARCHIVED;
    }

    public boolean isActive() {
        return status == CatalogStatus.ACTIVE;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public boolean isAllowDecimal() {
        return allowDecimal;
    }

    public CatalogStatus getStatus() {
        return status;
    }
}
