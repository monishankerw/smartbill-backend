package com.smartbill.tenant.web;

import com.smartbill.common.dto.ApiResponse;
import com.smartbill.common.dto.PaginatedResponse;
import com.smartbill.tenant.service.ShopService;
import com.smartbill.tenant.web.dto.ShopDtos;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Shops and branches of the caller's tenant. */
@RestController
@RequestMapping("/api/v1/shops")
public class ShopController {

    private final ShopService shops;

    public ShopController(ShopService shops) {
        this.shops = shops;
    }

    @GetMapping
    public ApiResponse<PaginatedResponse<ShopDtos.ShopResponse>> list(@RequestParam(required = false) String q,
                                                                     @RequestParam(required = false) Boolean active,
                                                                     @RequestParam(defaultValue = "0") int page,
                                                                     @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(shops.list(q, active, page, size));
    }

    @GetMapping("/{id}")
    public ApiResponse<ShopDtos.ShopResponse> get(@PathVariable UUID id) {
        return ApiResponse.success(shops.get(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('SHOP_OWNER')")
    public ApiResponse<ShopDtos.ShopResponse> create(@Valid @RequestBody ShopDtos.ShopRequest request) {
        return ApiResponse.success(shops.create(request), "Shop created");
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAuthority('shop:manage')")
    public ApiResponse<ShopDtos.ShopResponse> update(@PathVariable UUID id,
                                                     @Valid @RequestBody ShopDtos.ShopPatchRequest request) {
        return ApiResponse.success(shops.update(id, request), "Shop updated");
    }

    @PostMapping("/{id}/primary")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    public ApiResponse<ShopDtos.ShopResponse> makePrimary(@PathVariable UUID id) {
        return ApiResponse.success(shops.makePrimary(id), "Primary shop changed");
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    public ApiResponse<ShopDtos.ShopResponse> activate(@PathVariable UUID id) {
        return ApiResponse.success(shops.reactivate(id), "Shop activated");
    }

    /** Deactivates (soft-deletes) the shop. */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    public ApiResponse<ShopDtos.ShopResponse> deactivate(@PathVariable UUID id) {
        return ApiResponse.success(shops.deactivate(id), "Shop deactivated");
    }
}
