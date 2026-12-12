package com.smartbill.user.web.dto;

import com.smartbill.common.security.SmartBillRole;
import com.smartbill.user.domain.StaffMember;
import com.smartbill.user.domain.StaffStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Staff requests and responses. Matches the client's {@code User} ({@code role}, {@code shopId},
 * {@code active}); the plural {@code roles}/{@code shopIds} allow several of each.
 */
public final class StaffDtos {

    private StaffDtos() {
    }

    public record CreateStaffRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @Size(max = 20) String phone,
            SmartBillRole role,
            List<SmartBillRole> roles,
            @Size(max = 64) String shopId,
            List<@Size(max = 64) String> shopIds) {

        public Set<SmartBillRole> requestedRoles() {
            return merge(role, roles);
        }

        public Set<String> requestedShops() {
            return merge(shopId, shopIds);
        }
    }

    /** Partial update. A user may change their own name and phone; the rest needs {@code user:manage}. */
    public record UpdateStaffRequest(
            @Size(min = 1, max = 120) String name,
            @Size(max = 20) String phone,
            SmartBillRole role,
            List<SmartBillRole> roles,
            @Size(max = 64) String shopId,
            List<@Size(max = 64) String> shopIds,
            Boolean active) {

        public boolean changesAccess() {
            return role != null || roles != null || shopId != null || shopIds != null || active != null;
        }

        public Set<SmartBillRole> requestedRoles() {
            return role == null && roles == null ? null : merge(role, roles);
        }

        public Set<String> requestedShops() {
            return shopId == null && shopIds == null ? null : merge(shopId, shopIds);
        }
    }

    public record StaffResponse(
            String id,
            String name,
            String email,
            String phone,
            String role,
            List<String> roles,
            String shopId,
            List<String> shopIds,
            boolean active,
            StaffStatus status,
            String statusReason,
            Instant createdAt,
            Instant updatedAt) {

        public static StaffResponse from(StaffMember staff) {
            List<String> shops = staff.getShopIds().stream().sorted().toList();
            return new StaffResponse(staff.getId().toString(), staff.getFullName(), staff.getEmail(), staff.getPhone(),
                    staff.primaryRole().map(SmartBillRole::name).orElse(null),
                    staff.getRoles().stream().sorted().map(SmartBillRole::name).toList(),
                    shops.isEmpty() ? null : shops.getFirst(), shops, staff.getStatus() == StaffStatus.ACTIVE,
                    staff.getStatus(), staff.getStatusReason(), staff.getCreatedAt(), staff.getUpdatedAt());
        }
    }

    public record RoleResponse(String role, List<String> permissions, boolean assignableByYou) {
    }

    private static <T> Set<T> merge(T single, List<T> many) {
        Set<T> values = new LinkedHashSet<>();
        if (single != null && !(single instanceof String s && s.isBlank())) {
            values.add(single);
        }
        if (many != null) {
            many.stream().filter(v -> v != null && !(v instanceof String s && s.isBlank())).forEach(values::add);
        }
        return values;
    }
}
