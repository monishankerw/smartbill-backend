package com.smartbill.tenant.service;

import com.smartbill.common.exception.BusinessException;
import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.messaging.MalformedEventException;
import com.smartbill.common.tenant.TenantContext;
import com.smartbill.common.util.DateTimeUtils;
import com.smartbill.common.util.IndianStates;
import com.smartbill.tenant.domain.OnboardingStatus;
import com.smartbill.tenant.domain.Shop;
import com.smartbill.tenant.domain.Tenant;
import com.smartbill.tenant.events.TenantEvents;
import com.smartbill.tenant.repository.ShopRepository;
import com.smartbill.tenant.repository.TenantRepository;
import com.smartbill.tenant.repository.TenantSettingRepository;
import com.smartbill.tenant.web.dto.TenantDtos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Business onboarding: creates the tenant and its primary shop when the owner signs up (from the
 * {@code auth.user-registered} event), tracks the setup checklist and completes onboarding.
 */
@Service
public class OnboardingService {

    private static final Logger log = LoggerFactory.getLogger(OnboardingService.class);

    private final TenantRepository tenants;
    private final ShopRepository shops;
    private final TenantSettingRepository settings;
    private final TenantEventPublisher events;

    public OnboardingService(TenantRepository tenants, ShopRepository shops, TenantSettingRepository settings,
                             TenantEventPublisher events) {
        this.tenants = tenants;
        this.shops = shops;
        this.settings = settings;
        this.events = events;
    }

    /**
     * Creates the tenant and a primary shop named after the business. Must run with the new tenant
     * as context (the idempotent consumer does that). A second delivery is a no-op.
     */
    @Transactional
    public boolean onUserRegistered(TenantEvents.UserRegistered event) {
        UUID tenantId = uuid(event.tenantId(), "tenantId");
        UUID ownerId = uuid(event.userId(), "userId");
        if (event.businessName() == null || event.businessName().isBlank()) {
            throw new MalformedEventException("auth.user-registered without businessName");
        }
        if (!tenantId.toString().equals(TenantContext.requireTenantId())) {
            throw new MalformedEventException("Envelope tenant does not match payload tenant " + tenantId);
        }
        if (tenants.existsById(tenantId)) {
            log.info("Tenant {} already exists; ignoring repeated registration", tenantId);
            return false;
        }
        Tenant tenant = new Tenant(tenantId, ownerId, event.businessName().trim(), event.gstin(), event.phone(),
                event.email());
        tenants.save(tenant);

        Shop primary = event.primaryShopId() == null
                ? new Shop(event.businessName().trim(), "MAIN", true)
                : new Shop(uuid(event.primaryShopId(), "primaryShopId"), event.businessName().trim(), "MAIN", true);
        primary.update(event.businessName().trim(), event.gstin(), event.phone(), event.email(), null, null,
                IndianStates.codeFromGstin(event.gstin()).flatMap(IndianStates::nameForCode).orElse(null), null,
                event.name());
        shops.save(primary);

        events.tenantProfile(tenant, TenantEvents.TENANT_CREATED);
        events.shop(primary, TenantEvents.SHOP_CREATED);
        log.info("Onboarded tenant {} for owner {} with primary shop {}", tenantId, ownerId, primary.getId());
        return true;
    }

    /** {@code POST /internal/v1/tenants}: same as the registration event; true if newly created. */
    @Transactional
    public boolean createFromInternal(TenantDtos.CreateTenantRequest request) {
        return onUserRegistered(new TenantEvents.UserRegistered(request.ownerUserId(), request.tenantId(),
                request.ownerName(), request.email(), request.phone(), request.businessName(), request.gstin(),
                request.primaryShopId(), DateTimeUtils.nowUtc()));
    }

    @Transactional(readOnly = true)
    public TenantDtos.OnboardingResponse status() {
        Tenant tenant = currentTenant(tenants);
        List<TenantDtos.OnboardingStep> steps = steps(tenant);
        boolean ready = steps.stream().allMatch(TenantDtos.OnboardingStep::done);
        return new TenantDtos.OnboardingResponse(tenant.getOnboardingStatus().name(), ready, steps);
    }

    @Transactional
    public TenantDtos.OnboardingResponse complete() {
        Tenant tenant = currentTenant(tenants);
        if (tenant.getOnboardingStatus() == OnboardingStatus.COMPLETED) {
            return status();
        }
        List<String> missing = steps(tenant).stream().filter(step -> !step.done())
                .map(TenantDtos.OnboardingStep::label).toList();
        if (!missing.isEmpty()) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE_VIOLATION,
                    "Finish these steps first: " + String.join("; ", missing));
        }
        tenant.completeOnboarding(DateTimeUtils.nowUtc());
        events.onboardingCompleted(tenant);
        return status();
    }

    private List<TenantDtos.OnboardingStep> steps(Tenant tenant) {
        boolean shopReady = shops.findFirstByPrimaryTrue().map(Shop::hasCompleteAddress).orElse(false);
        return List.of(
                new TenantDtos.OnboardingStep("businessProfile", "Add the business address and state",
                        tenant.hasCompleteAddress()),
                new TenantDtos.OnboardingStep("primaryShop", "Add the primary shop's address", shopReady),
                new TenantDtos.OnboardingStep("tax", "Review GST settings", settings.findByKey("tax").isPresent()),
                new TenantDtos.OnboardingStep("invoice", "Review invoice settings",
                        settings.findByKey("invoice").isPresent()));
    }

    static Tenant currentTenant(TenantRepository tenants) {
        UUID tenantId = UUID.fromString(TenantContext.requireTenantId());
        return tenants.findById(tenantId).orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND,
                "Your business is still being set up. Please try again in a moment."));
    }

    private static UUID uuid(String value, String field) {
        try {
            return UUID.fromString(value);
        } catch (RuntimeException e) {
            throw new MalformedEventException("auth.user-registered has an invalid " + field);
        }
    }
}
