package com.smartbill.tenant.service;

import com.smartbill.common.dto.PaginatedResponse;
import com.smartbill.common.exception.BusinessException;
import com.smartbill.common.exception.DuplicateResourceException;
import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.exception.ResourceNotFoundException;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.common.security.SmartBillRole;
import com.smartbill.common.tenant.TenantContext;
import com.smartbill.common.tenant.TenantPrincipal;
import com.smartbill.common.web.PageResponses;
import com.smartbill.tenant.domain.Shop;
import com.smartbill.tenant.events.TenantEvents;
import com.smartbill.tenant.repository.ShopRepository;
import com.smartbill.tenant.web.dto.ShopDtos;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Shops and branches. Owners (and platform admins) see every shop of their tenant; other staff see
 * only the shops in their token's {@code shop_ids}. Tenant scoping itself is enforced by Hibernate.
 */
@Service
public class ShopService {

    public static final int MAX_PAGE_SIZE = 100;

    private final ShopRepository shops;
    private final TenantEventPublisher events;

    public ShopService(ShopRepository shops, TenantEventPublisher events) {
        this.shops = shops;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PaginatedResponse<ShopDtos.ShopResponse> list(String q, Boolean active, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Order.desc("primary"), Sort.Order.asc("name")));
        String pattern = q == null || q.isBlank() ? null : "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
        TenantPrincipal principal = TenantContext.require();
        Page<Shop> result;
        if (seesAllShops(principal)) {
            result = shops.search(pattern, active, pageable);
        } else {
            List<UUID> ids = principal.shopIds().stream().map(ShopService::parseOrNull).filter(Objects::nonNull).toList();
            result = ids.isEmpty() ? Page.empty(pageable) : shops.searchWithin(ids, pattern, active, pageable);
        }
        return PageResponses.from(result, ShopDtos.ShopResponse::from);
    }

    @Transactional(readOnly = true)
    public ShopDtos.ShopResponse get(UUID id) {
        return ShopDtos.ShopResponse.from(visibleShop(id));
    }

    @Transactional
    public ShopDtos.ShopResponse create(ShopDtos.ShopRequest request) {
        String code = request.code() == null || request.code().isBlank() ? nextBranchCode() : request.code();
        if (shops.existsByCode(code)) {
            throw new DuplicateResourceException("Shop", "code", code);
        }
        Shop shop = new Shop(request.name().trim(), code, false);
        shop.update(request.name().trim(), blankToNull(request.gstin()), blankToNull(request.phone()),
                blankToNull(request.email()), blankToNull(request.address()), blankToNull(request.city()),
                blankToNull(request.state()), blankToNull(request.pincode()), blankToNull(request.managerName()));
        requireKnownState(shop, request.state());
        try {
            shops.saveAndFlush(shop);
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateResourceException("Shop", "code", code);
        }
        events.shop(shop, TenantEvents.SHOP_CREATED);
        return ShopDtos.ShopResponse.from(shop);
    }

    /** {@code PUT /shops/{id}}: replaces the editable fields; the shop code never changes. */
    @Transactional
    public ShopDtos.ShopResponse update(UUID id, ShopDtos.ShopRequest request) {
        Shop shop = visibleShop(id);
        if (request.code() != null && !request.code().isBlank() && !request.code().equals(shop.getCode())) {
            throw new ValidationException("code", "The shop code cannot be changed");
        }
        shop.update(request.name().trim(), blankToNull(request.gstin()), blankToNull(request.phone()),
                blankToNull(request.email()), blankToNull(request.address()), blankToNull(request.city()),
                blankToNull(request.state()), blankToNull(request.pincode()), blankToNull(request.managerName()));
        requireKnownState(shop, request.state());
        events.shop(shop, TenantEvents.SHOP_UPDATED);
        return ShopDtos.ShopResponse.from(shop);
    }

    /** {@code PATCH /shops/{id}/status}: ACTIVE or INACTIVE (soft delete; history is kept). */
    @Transactional
    public ShopDtos.ShopResponse changeStatus(UUID id, String status) {
        return "ACTIVE".equals(status) ? reactivate(id) : deactivate(id);
    }

    @Transactional(readOnly = true)
    public ShopDtos.ShopProfile profile(UUID id, com.smartbill.tenant.domain.Tenant tenant) {
        Shop shop = visibleShop(id);
        return new ShopDtos.ShopProfile(shop.getId().toString(), shop.getTenantId(), shop.getName(), shop.getCode(),
                tenant.getBusinessName(), tenant.getLegalName(),
                shop.getGstin() != null ? shop.getGstin() : tenant.getGstin(), tenant.getPan(),
                shop.getPhone() != null ? shop.getPhone() : tenant.getPhone(),
                shop.getEmail() != null ? shop.getEmail() : tenant.getEmail(),
                shop.getAddress(), shop.getCity(), shop.getState(), shop.getStateCode(), shop.getPincode(),
                tenant.getLogoDataUrl(), shop.isPrimary(), shop.isActive());
    }

    /** Internal lookup for other services; the tenant comes from X-Tenant-Id (scoped by Hibernate). */
    @Transactional(readOnly = true)
    public ShopDtos.ShopResponse internalGet(UUID id) {
        return ShopDtos.ShopResponse.from(shops.findById(id).orElseThrow(() -> new ResourceNotFoundException("Shop", id)));
    }

    @Transactional
    public ShopDtos.ShopResponse makePrimary(UUID id) {
        Shop shop = visibleShop(id);
        if (!shop.isActive()) {
            throw new BusinessException("An inactive shop cannot be the primary shop");
        }
        if (shop.isPrimary()) {
            return ShopDtos.ShopResponse.from(shop);
        }
        shops.findFirstByPrimaryTrue().ifPresent(previous -> {
            previous.setPrimary(false);
            shops.saveAndFlush(previous);
            events.shop(previous, TenantEvents.SHOP_UPDATED);
        });
        shop.setPrimary(true);
        events.shop(shop, TenantEvents.SHOP_UPDATED);
        return ShopDtos.ShopResponse.from(shop);
    }

    /** Soft delete: the shop keeps its history (invoices, stock) but can no longer be used. */
    private ShopDtos.ShopResponse deactivate(UUID id) {
        Shop shop = visibleShop(id);
        if (shop.isPrimary()) {
            throw new BusinessException("Make another shop primary before deactivating this one");
        }
        if (shop.isActive()) {
            shop.setActive(false);
            events.shop(shop, TenantEvents.SHOP_UPDATED);
        }
        return ShopDtos.ShopResponse.from(shop);
    }

    private ShopDtos.ShopResponse reactivate(UUID id) {
        Shop shop = visibleShop(id);
        if (!shop.isActive()) {
            shop.setActive(true);
            events.shop(shop, TenantEvents.SHOP_UPDATED);
        }
        return ShopDtos.ShopResponse.from(shop);
    }

    private Shop visibleShop(UUID id) {
        Shop shop = shops.findById(id).orElseThrow(() -> new ResourceNotFoundException("Shop", id));
        TenantPrincipal principal = TenantContext.require();
        if (!seesAllShops(principal)) {
            TenantContext.requireShopAccess(id.toString());
        }
        return shop;
    }

    static boolean seesAllShops(TenantPrincipal principal) {
        return principal.isSuperAdmin() || principal.hasRole(SmartBillRole.SHOP_OWNER);
    }

    private String nextBranchCode() {
        for (long n = shops.count(); n < shops.count() + 1000; n++) {
            String candidate = "BR%02d".formatted(n);
            if (!shops.existsByCode(candidate)) {
                return candidate;
            }
        }
        throw new BusinessException(ErrorCode.CONFLICT, "Could not allocate a shop code; please provide one");
    }

    private static void requireKnownState(Shop shop, String stateName) {
        if (stateName != null && !stateName.isBlank() && shop.getStateCode() == null) {
            throw new ValidationException("state", "Unknown Indian state or union territory");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static UUID parseOrNull(String value) {
        try {
            return UUID.fromString(value);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
