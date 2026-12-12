package com.smartbill.common.security;


import java.util.Collection;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Default permissions granted by each platform role, written into the {@code permissions} claim.
 * Services authorise with {@code hasAuthority('<permission>')}. Shared by the auth service (token
 * claims) and the user service (role catalogue and assignment rules).
 */
public final class RolePermissions {

    public static final Set<String> ALL = Set.of(
            "shop:manage", "user:manage", "settings:manage", "subscription:manage",
            "product:read", "product:write",
            "inventory:read", "inventory:write",
            "invoice:create", "invoice:read", "invoice:cancel",
            "payment:collect", "payment:read", "payment:refund",
            "customer:read", "customer:write",
            "supplier:read", "supplier:write",
            "purchase:read", "purchase:write",
            "expense:read", "expense:write",
            "report:read", "audit:read");

    private static final Map<SmartBillRole, Set<String>> DEFAULTS = new EnumMap<>(SmartBillRole.class);

    static {
        Set<String> platform = new TreeSet<>(ALL);
        platform.add("platform:admin");
        DEFAULTS.put(SmartBillRole.SUPER_ADMIN, Set.copyOf(platform));
        DEFAULTS.put(SmartBillRole.SHOP_OWNER, ALL);
        DEFAULTS.put(SmartBillRole.MANAGER, ALL.stream()
                .filter(p -> !p.equals("subscription:manage") && !p.equals("settings:manage"))
                .collect(java.util.stream.Collectors.toUnmodifiableSet()));
        DEFAULTS.put(SmartBillRole.CASHIER, Set.of("product:read", "inventory:read", "customer:read",
                "customer:write", "invoice:create", "invoice:read", "payment:collect", "payment:read"));
        DEFAULTS.put(SmartBillRole.ACCOUNTANT, Set.of("invoice:read", "payment:read", "customer:read",
                "supplier:read", "purchase:read", "expense:read", "expense:write", "report:read"));
        DEFAULTS.put(SmartBillRole.INVENTORY_MANAGER, Set.of("product:read", "product:write", "inventory:read",
                "inventory:write", "purchase:read", "purchase:write", "supplier:read", "supplier:write"));
    }

    private RolePermissions() {
    }

    public static Set<String> forRole(SmartBillRole role) {
        return DEFAULTS.getOrDefault(role, Set.of());
    }

    public static Set<String> forRoles(Collection<SmartBillRole> roles) {
        Set<String> permissions = new TreeSet<>();
        for (SmartBillRole role : roles) {
            permissions.addAll(DEFAULTS.getOrDefault(role, Set.of()));
        }
        return permissions;
    }
}
