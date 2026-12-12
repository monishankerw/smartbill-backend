package com.smartbill.user.domain;

import com.smartbill.common.entity.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * Local read model of the tenant's shops, fed by {@code smartbill.tenant.shops} events, so staff
 * assignments can be validated without calling the tenant service.
 */
@Entity
@Table(name = "known_shops")
public class KnownShop extends TenantEntity {

    @Column(name = "name", length = 150, nullable = false)
    private String name;

    @Column(name = "code", length = 20, nullable = false)
    private String code;

    @Column(name = "is_primary", nullable = false)
    private boolean primary;

    @Column(name = "active", nullable = false)
    private boolean active;

    protected KnownShop() {
    }

    public KnownShop(UUID shopId) {
        assignId(shopId);
    }

    public void apply(String name, String code, boolean primary, boolean active) {
        this.name = name;
        this.code = code;
        this.primary = primary;
        this.active = active;
    }

    public String getName() {
        return name;
    }

    public String getCode() {
        return code;
    }

    public boolean isPrimary() {
        return primary;
    }

    public boolean isActive() {
        return active;
    }
}
