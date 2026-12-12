package com.smartbill.tenant.service;

import com.smartbill.common.outbox.OutboxEventPublisher;
import com.smartbill.common.util.DateTimeUtils;
import com.smartbill.tenant.config.TenantProperties;
import com.smartbill.tenant.domain.Shop;
import com.smartbill.tenant.domain.Tenant;
import com.smartbill.tenant.events.TenantEvents;
import org.springframework.stereotype.Component;

/** Writes tenant and shop events to the outbox, inside the caller's transaction. */
@Component
public class TenantEventPublisher {

    private final OutboxEventPublisher outbox;
    private final TenantProperties properties;

    public TenantEventPublisher(OutboxEventPublisher outbox, TenantProperties properties) {
        this.outbox = outbox;
        this.properties = properties;
    }

    public void tenantProfile(Tenant tenant, String eventType) {
        String tenantId = tenant.getId().toString();
        outbox.publish(properties.getTopics().getTenants(), "tenant", tenantId, eventType, 1, tenantId,
                new TenantEvents.TenantProfile(tenantId, tenant.getOwnerUserId().toString(), tenant.getBusinessName(),
                        tenant.getLegalName(), tenant.getGstin(), tenant.getState(), tenant.getStateCode(),
                        DateTimeUtils.nowUtc()));
    }

    public void onboardingCompleted(Tenant tenant) {
        String tenantId = tenant.getId().toString();
        outbox.publish(properties.getTopics().getTenants(), "tenant", tenantId, TenantEvents.ONBOARDING_COMPLETED, 1,
                tenantId, new TenantEvents.OnboardingCompleted(tenantId, tenant.getOnboardingCompletedAt()));
    }

    public void statusChanged(Tenant tenant, String reason) {
        String tenantId = tenant.getId().toString();
        outbox.publish(properties.getTopics().getTenants(), "tenant", tenantId, TenantEvents.STATUS_CHANGED, 1, tenantId,
                new TenantEvents.StatusChanged(tenantId, tenant.getStatus().name(), reason, DateTimeUtils.nowUtc()));
    }

    public void shop(Shop shop, String eventType) {
        String shopId = shop.ensureId().toString();
        outbox.publish(properties.getTopics().getShops(), "shop", shopId, eventType, 1, shop.getTenantId(),
                new TenantEvents.ShopChanged(shopId, shop.getTenantId(), shop.getName(), shop.getCode(), shop.getGstin(),
                        shop.getState(), shop.getStateCode(), shop.getCity(), shop.isPrimary(), shop.isActive(),
                        DateTimeUtils.nowUtc()));
    }
}
