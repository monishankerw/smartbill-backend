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

    public record OnboardingStep(String key, String label, boolean done) {
    }

    public record OnboardingResponse(String status, boolean readyToComplete, List<OnboardingStep> steps) {
    }
}
