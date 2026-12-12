package com.smartbill.tenant.service;

import com.smartbill.common.dto.PaginatedResponse;
import com.smartbill.common.web.PageResponses;
import com.smartbill.tenant.repository.TenantRepository;
import com.smartbill.tenant.web.dto.TenantDtos;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class TenantQueryService {

    private final TenantRepository tenants;
    private final TenantEventPublisher events;

    public TenantQueryService(TenantRepository tenants, TenantEventPublisher events) {
        this.tenants = tenants;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public com.smartbill.tenant.domain.Tenant currentEntity() {
        return OnboardingService.currentTenant(tenants);
    }

    @Transactional(readOnly = true)
    public TenantDtos.TenantResponse current() {
        return TenantDtos.TenantResponse.from(OnboardingService.currentTenant(tenants));
    }

    /** The caller's own tenant, or any tenant for a platform admin; others get 404. */
    @Transactional(readOnly = true)
    public TenantDtos.TenantResponse get(java.util.UUID id) {
        com.smartbill.common.tenant.TenantPrincipal caller = com.smartbill.common.tenant.TenantContext.require();
        boolean own = id.toString().equals(caller.tenantId());
        if (!own && !caller.hasPermission("platform:admin")) {
            throw new com.smartbill.common.exception.ResourceNotFoundException("Business", id);
        }
        return TenantDtos.TenantResponse.from(tenants.findById(id)
                .orElseThrow(() -> new com.smartbill.common.exception.ResourceNotFoundException("Business", id)));
    }

    /** Platform admin: suspend or reactivate a business. */
    @Transactional
    public TenantDtos.TenantResponse changeStatus(java.util.UUID id, TenantDtos.TenantStatusRequest request) {
        com.smartbill.tenant.domain.Tenant tenant = tenants.findById(id)
                .orElseThrow(() -> new com.smartbill.common.exception.ResourceNotFoundException("Business", id));
        if (tenant.getStatus() != request.status()) {
            tenant.changeStatus(request.status());
            events.statusChanged(tenant, request.reason());
        }
        return TenantDtos.TenantResponse.from(tenant);
    }

    /** Internal: status for other services (e.g. subscription and billing checks). */
    @Transactional(readOnly = true)
    public TenantDtos.TenantStatusResponse status(java.util.UUID id) {
        com.smartbill.tenant.domain.Tenant tenant = tenants.findById(id)
                .orElseThrow(() -> new com.smartbill.common.exception.ResourceNotFoundException("Business", id));
        return new TenantDtos.TenantStatusResponse(id.toString(), tenant.getStatus().name(),
                tenant.getOnboardingStatus().name());
    }

    /** Platform administration only (SUPER_ADMIN): every tenant. */
    @Transactional(readOnly = true)
    public PaginatedResponse<TenantDtos.TenantResponse> all(String q, int page, int size) {
        String pattern = q == null || q.isBlank() ? null : "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
        return PageResponses.from(tenants.search(pattern, PageRequest.of(Math.max(page, 0),
                Math.min(Math.max(size, 1), ShopService.MAX_PAGE_SIZE), Sort.by("createdAt").descending())),
                TenantDtos.TenantResponse::from);
    }
}
