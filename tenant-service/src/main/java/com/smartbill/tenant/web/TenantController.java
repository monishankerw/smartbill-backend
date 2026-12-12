package com.smartbill.tenant.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.smartbill.common.dto.ApiResponse;
import com.smartbill.common.dto.PaginatedResponse;
import com.smartbill.tenant.service.OnboardingService;
import com.smartbill.tenant.service.SettingsService;
import com.smartbill.tenant.service.TenantQueryService;
import com.smartbill.tenant.web.dto.TenantDtos;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Businesses ({@code /api/v1/tenants}, per the API catalog) plus the onboarding extension. */
@RestController
@RequestMapping("/api/v1/tenants")
public class TenantController {

    private final TenantQueryService tenants;
    private final OnboardingService onboarding;
    private final SettingsService settings;

    public TenantController(TenantQueryService tenants, OnboardingService onboarding, SettingsService settings) {
        this.tenants = tenants;
        this.onboarding = onboarding;
        this.settings = settings;
    }

    /** Platform admin: all businesses. */
    @GetMapping
    @PreAuthorize("hasAuthority('platform:admin')")
    public ApiResponse<PaginatedResponse<TenantDtos.TenantResponse>> all(@RequestParam(required = false) String q,
                                                                        @RequestParam(defaultValue = "0") int page,
                                                                        @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(tenants.all(q, page, size));
    }

    @GetMapping("/me")
    public ApiResponse<TenantDtos.TenantResponse> me() {
        return ApiResponse.success(tenants.current());
    }

    /** Updates the business profile (same body as {@code PUT /settings/business}). */
    @PutMapping("/me")
    @PreAuthorize("hasAuthority('settings:manage')")
    public ApiResponse<Object> updateMe(@RequestBody JsonNode body) {
        return ApiResponse.success(settings.put(SettingsService.BUSINESS_PROFILE, body), "Business updated");
    }

    /** Own business, or any business for a platform admin (others: 404). */
    @GetMapping("/{id}")
    public ApiResponse<TenantDtos.TenantResponse> get(@PathVariable UUID id) {
        return ApiResponse.success(tenants.get(id));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('platform:admin')")
    public ApiResponse<TenantDtos.TenantResponse> changeStatus(@PathVariable UUID id,
                                                               @Valid @RequestBody TenantDtos.TenantStatusRequest request) {
        return ApiResponse.success(tenants.changeStatus(id, request), "Business status changed");
    }

    /** Extension: onboarding checklist. */
    @GetMapping("/me/onboarding")
    public ApiResponse<TenantDtos.OnboardingResponse> onboarding() {
        return ApiResponse.success(onboarding.status());
    }

    /** Extension: complete onboarding once every step is done (422 otherwise). */
    @PostMapping("/me/onboarding/complete")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    public ApiResponse<TenantDtos.OnboardingResponse> completeOnboarding() {
        return ApiResponse.success(onboarding.complete(), "Onboarding completed");
    }
}
