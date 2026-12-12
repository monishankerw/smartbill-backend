package com.smartbill.tenant.web;

import com.smartbill.common.dto.ApiResponse;
import com.smartbill.common.dto.PaginatedResponse;
import com.smartbill.tenant.service.OnboardingService;
import com.smartbill.tenant.service.TenantQueryService;
import com.smartbill.tenant.web.dto.TenantDtos;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tenants")
public class TenantController {

    private final TenantQueryService tenants;
    private final OnboardingService onboarding;

    public TenantController(TenantQueryService tenants, OnboardingService onboarding) {
        this.tenants = tenants;
        this.onboarding = onboarding;
    }

    @GetMapping("/me")
    public ApiResponse<TenantDtos.TenantResponse> me() {
        return ApiResponse.success(tenants.current());
    }

    @GetMapping("/me/onboarding")
    public ApiResponse<TenantDtos.OnboardingResponse> onboarding() {
        return ApiResponse.success(onboarding.status());
    }

    @PostMapping("/me/onboarding/complete")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    public ApiResponse<TenantDtos.OnboardingResponse> completeOnboarding() {
        return ApiResponse.success(onboarding.complete(), "Onboarding completed");
    }

    @GetMapping
    @PreAuthorize("hasAuthority('platform:admin')")
    public ApiResponse<PaginatedResponse<TenantDtos.TenantResponse>> all(@RequestParam(required = false) String q,
                                                                        @RequestParam(defaultValue = "0") int page,
                                                                        @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(tenants.all(q, page, size));
    }
}
