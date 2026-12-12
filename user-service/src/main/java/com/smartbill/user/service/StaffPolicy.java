package com.smartbill.user.service;

import com.smartbill.common.exception.ForbiddenException;
import com.smartbill.common.security.SmartBillRole;
import com.smartbill.common.tenant.TenantPrincipal;
import com.smartbill.user.domain.StaffMember;

import java.util.EnumSet;
import java.util.Set;

/**
 * Who may manage whom.
 * <ul>
 *   <li>Owners (and platform admins) manage every staff member except owners, and assign
 *       MANAGER, CASHIER, ACCOUNTANT and INVENTORY_MANAGER.</li>
 *   <li>Managers ({@code user:manage}) assign only CASHIER and INVENTORY_MANAGER, only within shops
 *       they belong to, and only to staff whose roles and shops are already within that reach.</li>
 *   <li>Nobody changes their own roles, shops or status, and owner accounts are never managed here.</li>
 * </ul>
 */
public final class StaffPolicy {

    private static final Set<SmartBillRole> OWNER_ASSIGNABLE = EnumSet.of(SmartBillRole.MANAGER, SmartBillRole.CASHIER,
            SmartBillRole.ACCOUNTANT, SmartBillRole.INVENTORY_MANAGER);
    private static final Set<SmartBillRole> MANAGER_ASSIGNABLE = EnumSet.of(SmartBillRole.CASHIER,
            SmartBillRole.INVENTORY_MANAGER);

    private StaffPolicy() {
    }

    public static boolean isOwnerLevel(TenantPrincipal caller) {
        return caller.isSuperAdmin() || caller.hasRole(SmartBillRole.SHOP_OWNER);
    }

    public static Set<SmartBillRole> assignableRoles(TenantPrincipal caller) {
        if (isOwnerLevel(caller)) {
            return OWNER_ASSIGNABLE;
        }
        if (caller.hasPermission("user:manage")) {
            return MANAGER_ASSIGNABLE;
        }
        return Set.of();
    }

    /**
     * Checks roles and shops a caller wants to grant. Custom roles: owners may grant any; managers
     * only those whose permissions they hold themselves.
     */
    public static void checkGrant(TenantPrincipal caller, Set<SmartBillRole> roles, Set<String> customPermissions,
                                  Set<String> shops) {
        Set<SmartBillRole> assignable = assignableRoles(caller);
        for (SmartBillRole role : roles) {
            if (!assignable.contains(role)) {
                throw new ForbiddenException("You cannot assign the role " + role);
            }
        }
        if (!isOwnerLevel(caller) && !caller.permissions().containsAll(customPermissions)) {
            throw new ForbiddenException("You cannot assign a role with permissions you do not have");
        }
        if (!isOwnerLevel(caller) && !caller.shopIds().containsAll(shops)) {
            throw new ForbiddenException("You can only assign shops you belong to");
        }
    }

    /** Checks that the caller may change the access (roles, shops, status) of {@code target}. */
    public static void checkManage(TenantPrincipal caller, StaffMember target, Set<String> targetCustomPermissions) {
        if (target.getId().toString().equals(caller.userId())) {
            throw new ForbiddenException("You cannot change your own roles, shops or status");
        }
        if (target.isOwner()) {
            throw new ForbiddenException("Owner accounts cannot be changed here");
        }
        if (isOwnerLevel(caller)) {
            return;
        }
        if (!assignableRoles(caller).containsAll(target.getRoles())
                || !caller.permissions().containsAll(targetCustomPermissions)
                || !caller.shopIds().containsAll(target.getShopIds())) {
            throw new ForbiddenException("This staff member is outside your shops or authority");
        }
    }
}
