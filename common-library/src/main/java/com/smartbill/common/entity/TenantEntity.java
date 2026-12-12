package com.smartbill.common.entity;

import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.exception.ForbiddenException;
import com.smartbill.common.tenant.TenantContext;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreRemove;
import jakarta.persistence.PreUpdate;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;

/**
 * Superclass for tenant-owned rows. The tenant is stamped from {@link TenantContext} on insert and
 * can never change; writes against another tenant's row are rejected. Reads are isolated by the
 * {@value #TENANT_FILTER} Hibernate filter, which each service enables per request (Phase 3).
 */
@MappedSuperclass
@FilterDef(name = TenantEntity.TENANT_FILTER,
        parameters = @ParamDef(name = TenantEntity.TENANT_PARAMETER, type = String.class))
@Filter(name = TenantEntity.TENANT_FILTER, condition = "tenant_id = :" + TenantEntity.TENANT_PARAMETER)
public abstract class TenantEntity extends BaseEntity {

    public static final String TENANT_FILTER = "tenantFilter";
    public static final String TENANT_PARAMETER = "tenantId";

    @Column(name = "tenant_id", nullable = false, updatable = false, length = 64)
    private String tenantId;

    @PrePersist
    protected void onTenantPrePersist() {
        String current = TenantContext.requireTenantId();
        if (tenantId == null) {
            tenantId = current;
        } else if (!tenantId.equals(current)) {
            throw new ForbiddenException(ErrorCode.TENANT_ACCESS_DENIED, "Cannot create a record for another tenant");
        }
    }

    @PreUpdate
    @PreRemove
    protected void onTenantWrite() {
        if (!TenantContext.requireTenantId().equals(tenantId)) {
            throw new ForbiddenException(ErrorCode.TENANT_ACCESS_DENIED, "Cannot modify a record of another tenant");
        }
    }

    public String getTenantId() {
        return tenantId;
    }
}
