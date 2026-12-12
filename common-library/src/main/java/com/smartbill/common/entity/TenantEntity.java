package com.smartbill.common.entity;

import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.exception.ForbiddenException;
import com.smartbill.common.tenant.TenantContext;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreRemove;
import jakarta.persistence.PreUpdate;
import org.hibernate.annotations.TenantId;

/**
 * Superclass for tenant-owned rows, using Hibernate's discriminator multi-tenancy ({@link TenantId}).
 * <ul>
 *   <li>Every query, {@code find} and bulk statement of a session is restricted to that session's
 *       tenant, which {@link com.smartbill.common.jpa.TenantIdentifierResolver} takes from the verified
 *       {@link TenantContext} when the session opens; no service code has to remember a filter.</li>
 *   <li>The tenant is stamped on insert and can never change; writes against another tenant's row
 *       are rejected.</li>
 *   <li>Without a tenant context, sessions see no tenant rows at all (fail closed).</li>
 * </ul>
 * Consequence: set the tenant context <em>before</em> the transaction starts (the request filter
 * and {@link com.smartbill.common.messaging.IdempotentEventProcessor} do this).
 */
@MappedSuperclass
public abstract class TenantEntity extends BaseEntity {

    @TenantId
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
