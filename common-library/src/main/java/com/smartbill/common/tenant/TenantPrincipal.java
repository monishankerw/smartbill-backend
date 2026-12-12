package com.smartbill.common.tenant;

import com.smartbill.common.security.SmartBillRole;

import java.util.Objects;
import java.util.Set;

/**
 * The verified identity of the current caller, built only from a validated JWT.
 *
 * @param userId       JWT subject
 * @param tenantId     tenant the user belongs to; null only for SUPER_ADMIN platform users
 * @param roles        recognised platform roles
 * @param permissions  fine-grained permission strings such as {@code invoice:create}
 * @param shopIds      shops in the tenant this user may act on
 * @param activeShopId shop selected for this request, already checked against {@code shopIds}
 */
public record TenantPrincipal(
        String userId,
        String tenantId,
        Set<SmartBillRole> roles,
        Set<String> permissions,
        Set<String> shopIds,
        String activeShopId) {

    public TenantPrincipal {
        Objects.requireNonNull(userId, "userId");
        roles = roles == null ? Set.of() : Set.copyOf(roles);
        permissions = permissions == null ? Set.of() : Set.copyOf(permissions);
        shopIds = shopIds == null ? Set.of() : Set.copyOf(shopIds);
    }

    /** Identity used by background work (event consumers, jobs) acting for one tenant. */
    public static final String SYSTEM_USER = "system";

    public static TenantPrincipal system(String tenantId) {
        return new TenantPrincipal(SYSTEM_USER, tenantId, Set.of(), Set.of(), Set.of(), null);
    }

    public boolean hasRole(SmartBillRole role) {
        return roles.contains(role);
    }

    public boolean isSuperAdmin() {
        return hasRole(SmartBillRole.SUPER_ADMIN);
    }

    public boolean hasPermission(String permission) {
        return permissions.contains(permission);
    }

    /** SUPER_ADMIN may act on any shop; everyone else only on shops listed in the token. */
    public boolean canAccessShop(String shopId) {
        return shopId != null && (isSuperAdmin() || shopIds.contains(shopId));
    }
}
