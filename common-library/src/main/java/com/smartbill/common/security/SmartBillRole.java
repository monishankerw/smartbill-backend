package com.smartbill.common.security;

import java.util.Locale;
import java.util.Optional;

/** Platform roles carried in the {@code roles} JWT claim. */
public enum SmartBillRole {
    SUPER_ADMIN,
    SHOP_OWNER,
    MANAGER,
    CASHIER,
    ACCOUNTANT,
    INVENTORY_MANAGER;

    /** Spring Security authority name, e.g. {@code ROLE_SHOP_OWNER}. */
    public String authority() {
        return "ROLE_" + name();
    }

    /** Parses {@code SHOP_OWNER} or {@code ROLE_SHOP_OWNER} (any case); empty for unknown values. */
    public static Optional<SmartBillRole> parse(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (normalized.startsWith("ROLE_")) {
            normalized = normalized.substring("ROLE_".length());
        }
        try {
            return Optional.of(SmartBillRole.valueOf(normalized));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
