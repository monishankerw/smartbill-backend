package com.smartbill.inventory.service;

import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.exception.ForbiddenException;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.common.security.SmartBillRole;
import com.smartbill.common.tenant.TenantContext;
import com.smartbill.common.tenant.TenantPrincipal;
import com.smartbill.inventory.domain.ShopInfo;
import com.smartbill.inventory.repository.ShopInfoRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Shop-level authorisation: owners and platform admins may use any shop of their tenant; other
 * staff only the shops in their token. Stock can only move through active shops.
 */
@Component
public class ShopGuard {

    private final ShopInfoRepository shops;

    public ShopGuard(ShopInfoRepository shops) {
        this.shops = shops;
    }

    /** Access check for reads (inactive shops are still readable). */
    public void requireAccess(UUID shopId) {
        TenantPrincipal caller = TenantContext.require();
        if (isServiceOrOwner(caller)) {
            return;
        }
        if (!caller.canAccessShop(shopId.toString())) {
            throw new ForbiddenException(ErrorCode.SHOP_ACCESS_DENIED, "You do not have access to this shop");
        }
    }

    /** Access check plus "the shop exists and is active", for stock-changing operations. */
    public ShopInfo requireActive(UUID shopId) {
        requireAccess(shopId);
        ShopInfo shop = shops.findById(shopId)
                .orElseThrow(() -> new ValidationException("shopId", "Unknown shop (or not synchronised yet)"));
        if (!shop.isActive()) {
            throw new ValidationException("shopId", "The shop is inactive");
        }
        return shop;
    }

    /** Shops the caller may see; {@code null} means all shops of the tenant. */
    public List<UUID> visibleShops() {
        TenantPrincipal caller = TenantContext.require();
        if (isServiceOrOwner(caller)) {
            return null;
        }
        List<UUID> ids = caller.shopIds().stream().map(ShopGuard::parse).filter(Objects::nonNull).toList();
        return ids.isEmpty() ? List.of(new UUID(0, 0)) : ids;
    }

    private static boolean isServiceOrOwner(TenantPrincipal caller) {
        return caller.isSuperAdmin() || caller.hasRole(SmartBillRole.SHOP_OWNER) || caller.userId().startsWith("service:")
                || TenantPrincipal.SYSTEM_USER.equals(caller.userId());
    }

    private static UUID parse(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
