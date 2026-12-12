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

    public TenantQueryService(TenantRepository tenants) {
        this.tenants = tenants;
    }

    @Transactional(readOnly = true)
    public TenantDtos.TenantResponse current() {
        return TenantDtos.TenantResponse.from(OnboardingService.currentTenant(tenants));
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
