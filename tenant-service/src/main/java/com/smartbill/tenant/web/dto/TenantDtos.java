package com.smartbill.tenant.web.dto;

import com.smartbill.tenant.domain.Tenant;

import java.time.Instant;
import java.util.List;

public final class TenantDtos {

    private TenantDtos() {
    }

    public record TenantResponse(
            String id,
            String ownerUserId,
            String businessName,
            String legalName,
            String gstin,
            String phone,
            String email,
            String state,
            String stateCode,
            String status,
            String onboardingStatus,
            Instant onboardingCompletedAt,
            Instant createdAt) {

        public static TenantResponse from(Tenant tenant) {
            return new TenantResponse(tenant.getId().toString(), tenant.getOwnerUserId().toString(),
                    tenant.getBusinessName(), tenant.getLegalName(), tenant.getGstin(), tenant.getPhone(),
                    tenant.getEmail(), tenant.getState(), tenant.getStateCode(), tenant.getStatus().name(),
                    tenant.getOnboardingStatus().name(), tenant.getOnboardingCompletedAt(), tenant.getCreatedAt());
        }
    }

    /** {@code PATCH /tenants/{id}/status} (platform admin). */
    public record TenantStatusRequest(@jakarta.validation.constraints.NotNull com.smartbill.tenant.domain.TenantStatus status,
                                      @jakarta.validation.constraints.Size(max = 255) String reason) {
    }

    public record TenantStatusResponse(String tenantId, String status, String onboardingStatus) {
    }

    /** {@code POST /internal/v1/tenants}: synchronous onboarding, same data as {@code auth.user-registered}. */
    public record CreateTenantRequest(
            @jakarta.validation.constraints.NotBlank String tenantId,
            @jakarta.validation.constraints.NotBlank String ownerUserId,
            @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 120) String ownerName,
            @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 150) String businessName,
            @jakarta.validation.constraints.Size(max = 15) String gstin,
            @jakarta.validation.constraints.Size(max = 20) String phone,
            @jakarta.validation.constraints.Size(max = 254) String email,
            String primaryShopId) {
    }

    public record OnboardingStep(String key, String label, boolean done) {
    }

    public record OnboardingResponse(String status, boolean readyToComplete, List<OnboardingStep> steps) {
    }
}
