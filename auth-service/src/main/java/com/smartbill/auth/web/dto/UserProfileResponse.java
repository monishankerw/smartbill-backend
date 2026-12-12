package com.smartbill.auth.web.dto;

import com.smartbill.auth.domain.UserAccount;
import com.smartbill.common.security.SmartBillRole;

import java.time.Instant;
import java.util.List;

/**
 * The signed-in user as the web client sees it. {@code role} is the highest-privilege role and
 * {@code shopId} the default shop (the only one, or null), matching the client's {@code User}.
 */
public record UserProfileResponse(
        String id,
        String tenantId,
        String name,
        String email,
        String phone,
        String role,
        List<String> roles,
        String shopId,
        List<String> shopIds,
        boolean active,
        boolean emailVerified,
        Instant createdAt) {

    public static UserProfileResponse from(UserAccount user) {
        List<String> shops = user.getShopIds().stream().sorted().toList();
        return new UserProfileResponse(
                user.getId().toString(),
                user.getTenantId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.primaryRole().map(SmartBillRole::name).orElse(null),
                user.getRoles().stream().sorted().map(SmartBillRole::name).toList(),
                shops.size() == 1 ? shops.getFirst() : null,
                shops,
                user.isActive(),
                user.isEmailVerified(),
                user.getCreatedAt());
    }
}
