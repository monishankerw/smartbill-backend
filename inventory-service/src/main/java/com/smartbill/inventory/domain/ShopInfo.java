package com.smartbill.inventory.domain;

import com.smartbill.common.entity.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

/** Read model of shops (from {@code smartbill.tenant.shops}): stock moves only through active shops. */
@Entity
@Table(name = "shop_info")
public class ShopInfo extends TenantEntity {

    @Column(name = "name", length = 150, nullable = false)
    private String name;

    @Column(name = "code", length = 20, nullable = false)
    private String code;

    @Column(name = "active", nullable = false)
    private boolean active;

    protected ShopInfo() {
    }

    public ShopInfo(UUID shopId) {
        assignId(shopId);
    }

    public void apply(String name, String code, boolean active) {
        this.name = name;
        this.code = code;
        this.active = active;
    }

    public String getName() {
        return name;
    }

    public String getCode() {
        return code;
    }

    public boolean isActive() {
        return active;
    }
}
