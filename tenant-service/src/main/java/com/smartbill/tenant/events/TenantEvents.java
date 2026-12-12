package com.smartbill.tenant.events;

import java.time.Instant;

/** Events produced and consumed by the tenant service. Kafka key: the aggregate ID. */
public final class TenantEvents {

    public static final String TENANT_CREATED = "tenant.tenant-created";
    public static final String TENANT_PROFILE_UPDATED = "tenant.profile-updated";
    public static final String ONBOARDING_COMPLETED = "tenant.onboarding-completed";
    public static final String STATUS_CHANGED = "tenant.status-changed";
    public static final String SHOP_CREATED = "tenant.shop-created";
    public static final String SHOP_UPDATED = "tenant.shop-updated";
    /** Consumed: published by the auth service when a business owner signs up. */
    public static final String AUTH_USER_REGISTERED = "auth.user-registered";

    private TenantEvents() {
    }

    /** Business identity other services need on documents (invoices) and for GST place of supply. */
    public record TenantProfile(String tenantId, String ownerUserId, String businessName, String legalName, String gstin,
                                String state, String stateCode, Instant changedAt) {
    }

    public record OnboardingCompleted(String tenantId, Instant completedAt) {
    }

    public record StatusChanged(String tenantId, String status, String reason, Instant changedAt) {
    }

    /** Full state of a shop after a change, so consumers can upsert without ordering assumptions. */
    public record ShopChanged(String shopId, String tenantId, String name, String code, String gstin, String state,
                              String stateCode, String city, boolean primary, boolean active, Instant changedAt) {
    }

    /** Payload of {@code auth.user-registered} (version 1). */
    public record UserRegistered(String userId, String tenantId, String name, String email, String phone,
                                 String businessName, String gstin, String primaryShopId, Instant registeredAt) {
    }
}
