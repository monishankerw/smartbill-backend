package com.smartbill.tenant.domain;

import com.smartbill.common.entity.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** One settings section of a tenant (invoice, tax, payment, notifications), stored as validated JSON. */
@Entity
@Table(name = "tenant_settings")
public class TenantSetting extends TenantEntity {

    @Column(name = "setting_key", length = 40, nullable = false, updatable = false)
    private String key;

    @Column(name = "setting_value", columnDefinition = "mediumtext", nullable = false)
    private String value;

    protected TenantSetting() {
    }

    public TenantSetting(String key, String value) {
        this.key = key;
        this.value = value;
    }

    public String getKey() {
        return key;
    }

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value;
    }
}
