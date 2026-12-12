package com.smartbill.common.entity;

import com.smartbill.common.tenant.TenantContext;
import com.smartbill.common.util.DateTimeUtils;
import com.smartbill.common.util.IdGenerator;
import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Version;
import org.hibernate.Hibernate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * Technical columns shared by every table: a UUIDv7 primary key (stored as CHAR(36)), UTC audit
 * timestamps, the acting user and an optimistic-locking version. IDs are strings on the wire, as
 * the Angular client expects, and can be assigned before persisting (see {@link #ensureId()}).
 */
@MappedSuperclass
public abstract class BaseEntity {

    static final String SYSTEM_USER = "system";

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", length = 36, nullable = false, updatable = false)
    private UUID id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "created_by", length = 64, updatable = false)
    private String createdBy;

    @Column(name = "updated_by", length = 64)
    private String updatedBy;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @PrePersist
    protected void onBasePrePersist() {
        ensureId();
        Instant now = DateTimeUtils.nowUtc();
        String actor = TenantContext.currentUserId().orElse(SYSTEM_USER);
        createdAt = now;
        updatedAt = now;
        createdBy = actor;
        updatedBy = actor;
    }

    @PreUpdate
    protected void onBasePreUpdate() {
        updatedAt = DateTimeUtils.nowUtc();
        updatedBy = TenantContext.currentUserId().orElse(SYSTEM_USER);
    }

    public UUID getId() {
        return id;
    }

    /**
     * Uses an ID that was created elsewhere, e.g. the user ID issued by the auth service or the
     * tenant ID from a registration event. Only allowed before the first save.
     */
    protected final void assignId(UUID externalId) {
        if (id != null && !id.equals(externalId)) {
            throw new IllegalStateException("ID already assigned");
        }
        id = java.util.Objects.requireNonNull(externalId, "externalId");
    }

    /** Assigns a new ID if none is set yet and returns it; lets callers reference the row before flush. */
    public UUID ensureId() {
        if (id == null) {
            id = IdGenerator.newId();
        }
        return id;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public Long getVersion() {
        return version;
    }

    @Override
    public final boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || Hibernate.getClass(this) != Hibernate.getClass(other)) {
            return false;
        }
        UUID otherId = ((BaseEntity) other).getId();
        return id != null && id.equals(otherId);
    }

    @Override
    public final int hashCode() {
        return Hibernate.getClass(this).hashCode();
    }
}
