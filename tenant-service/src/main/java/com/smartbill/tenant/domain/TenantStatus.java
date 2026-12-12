package com.smartbill.tenant.domain;

public enum TenantStatus {
    ACTIVE,
    /** Blocked by the platform (e.g. unpaid subscription); enforced by the subscription service (Phase 13). */
    SUSPENDED
}
