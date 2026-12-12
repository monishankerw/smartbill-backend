package com.smartbill.tenant.web;

import com.smartbill.common.dto.ApiResponse;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.common.messaging.MalformedEventException;
import com.smartbill.common.tenant.TenantContext;
import com.smartbill.tenant.service.OnboardingService;
import com.smartbill.tenant.service.ShopService;
import com.smartbill.tenant.service.TenantQueryService;
import com.smartbill.tenant.web.dto.ShopDtos;
import com.smartbill.tenant.web.dto.TenantDtos;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Backend-only endpoints (service token; tenant in X-Tenant-Id; never routed by the gateway):
 * {@code POST /internal/v1/tenants}, {@code GET /internal/v1/tenants/{id}/status},
 * {@code GET /internal/v1/shops/{id}}.
 */
@RestController
@RequestMapping("/internal/v1")
public class InternalTenantController {

    private final OnboardingService onboarding;
    private final TenantQueryService tenants;
    private final ShopService shops;

    public InternalTenantController(OnboardingService onboarding, TenantQueryService tenants, ShopService shops) {
        this.onboarding = onboarding;
        this.tenants = tenants;
        this.shops = shops;
    }

    /** Synchronous onboarding (idempotent): 201 when created, 200 when the tenant already existed. */
    @PostMapping("/tenants")
    public ResponseEntity<ApiResponse<TenantDtos.TenantStatusResponse>> create(
            @Valid @RequestBody TenantDtos.CreateTenantRequest request) {
        if (!request.tenantId().equals(TenantContext.requireTenantId())) {
            throw new ValidationException("tenantId", "Must equal the X-Tenant-Id header");
        }
        boolean created;
        try {
            created = onboarding.createFromInternal(request);
        } catch (MalformedEventException e) {
            throw new ValidationException(e.getMessage());
        }
        return ResponseEntity.status(created ? HttpStatus.CREATED : HttpStatus.OK)
                .body(ApiResponse.success(tenants.status(UUID.fromString(request.tenantId()))));
    }

    @GetMapping("/tenants/{id}/status")
    public ApiResponse<TenantDtos.TenantStatusResponse> status(@PathVariable UUID id) {
        return ApiResponse.success(tenants.status(id));
    }

    /** A shop of the tenant in X-Tenant-Id (404 for any other tenant's shop). */
    @GetMapping("/shops/{id}")
    public ApiResponse<ShopDtos.ShopResponse> shop(@PathVariable UUID id) {
        return ApiResponse.success(shops.internalGet(id));
    }
}
