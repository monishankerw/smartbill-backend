package com.smartbill.tenant.web;

import com.smartbill.common.dto.ApiResponse;
import com.smartbill.common.dto.PaginatedResponse;
import com.smartbill.tenant.service.ShopService;
import com.smartbill.tenant.service.TenantQueryService;
import com.smartbill.tenant.web.dto.ShopDtos;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Shops and branches of the caller's tenant ({@code /api/v1/shops}, per the API catalog). */
@RestController
@RequestMapping("/api/v1/shops")
public class ShopController {

    private final ShopService shops;
    private final TenantQueryService tenants;

    public ShopController(ShopService shops, TenantQueryService tenants) {
        this.shops = shops;
        this.tenants = tenants;
    }

    /** All shops the caller may access (owners: every shop of the tenant). */
    @GetMapping
    public ApiResponse<PaginatedResponse<ShopDtos.ShopResponse>> list(@RequestParam(required = false) String q,
                                                                     @RequestParam(required = false) Boolean active,
                                                                     @RequestParam(defaultValue = "0") int page,
                                                                     @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(shops.list(q, active, page, size));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('SHOP_OWNER')")
    public ApiResponse<ShopDtos.ShopResponse> create(@Valid @RequestBody ShopDtos.ShopRequest request) {
        return ApiResponse.success(shops.create(request), "Shop created");
    }

    @GetMapping("/{id}")
    public ApiResponse<ShopDtos.ShopResponse> get(@PathVariable UUID id) {
        return ApiResponse.success(shops.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('shop:manage')")
    public ApiResponse<ShopDtos.ShopResponse> update(@PathVariable UUID id, @Valid @RequestBody ShopDtos.ShopRequest request) {
        return ApiResponse.success(shops.update(id, request), "Shop updated");
    }

    /** {@code {"status":"ACTIVE"|"INACTIVE"}}; the primary shop cannot be deactivated. */
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    public ApiResponse<ShopDtos.ShopResponse> changeStatus(@PathVariable UUID id,
                                                           @Valid @RequestBody ShopDtos.ShopStatusRequest request) {
        return ApiResponse.success(shops.changeStatus(id, request.status()), "Shop status changed");
    }

    /** Business and shop identity as printed on invoices and receipts. */
    @GetMapping("/{id}/profile")
    public ApiResponse<ShopDtos.ShopProfile> profile(@PathVariable UUID id) {
        return ApiResponse.success(shops.profile(id, tenants.currentEntity()));
    }

    /** Extension (used by the web client): make this the primary shop. */
    @PostMapping("/{id}/primary")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    public ApiResponse<ShopDtos.ShopResponse> makePrimary(@PathVariable UUID id) {
        return ApiResponse.success(shops.makePrimary(id), "Primary shop changed");
    }
}
