package com.smartbill.user.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Requests and responses of {@code /api/v1/users}, {@code /roles} and {@code /permissions}.
 * A role ID is either a system role name ({@code CASHIER}) or a custom role's UUID.
 */
public final class StaffDtos {

    private StaffDtos() {
    }

    public record CreateStaffRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @Size(max = 20) String phone,
            @Size(max = 64) String role,
            List<@Size(max = 64) String> roles,
            @Size(max = 64) String shopId,
            List<@Size(max = 64) String> shopIds) {

        public Set<String> requestedRoles() {
            return merge(role, roles);
        }

        public Set<String> requestedShops() {
            return merge(shopId, shopIds);
        }
    }

    /** {@code PUT /users/{id}}: profile fields, plus roles/shops when the caller may manage the user. */
    public record UpdateStaffRequest(
            @Size(min = 1, max = 120) String name,
            @Size(max = 20) String phone,
            @Size(max = 64) String role,
            List<@Size(max = 64) String> roles,
            @Size(max = 64) String shopId,
            List<@Size(max = 64) String> shopIds) {

        public Set<String> requestedRoles() {
            return role == null && roles == null ? null : merge(role, roles);
        }

        public Set<String> requestedShops() {
            return shopId == null && shopIds == null ? null : merge(shopId, shopIds);
        }
    }

    /** {@code PUT /users/me}. */
    public record UpdateProfileRequest(@Size(min = 1, max = 120) String name, @Size(max = 20) String phone) {
    }

    /** {@code PATCH /users/{id}/status}. */
    public record StatusRequest(@NotBlank @Pattern(regexp = "ACTIVE|DISABLED") String status) {
    }

    public record AssignRolesRequest(@NotNull List<@Size(max = 64) String> roles) {
    }

    public record AssignShopsRequest(@NotNull List<@Size(max = 64) String> shopIds) {
    }

    public record RoleRef(String id, String name, String type) {
    }

    public record StaffResponse(
            String id,
            String name,
            String email,
            String phone,
            String role,
            List<String> roles,
            List<RoleRef> customRoles,
            List<String> permissions,
            String shopId,
            List<String> shopIds,
            boolean active,
            String status,
            String statusReason,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record UserRolesResponse(List<String> systemRoles, List<RoleRef> customRoles, List<String> permissions) {
    }

    public record ShopRef(String id, String name, String code, boolean primary, boolean active) {
    }

    public record UserShopsResponse(List<String> shopIds, List<ShopRef> shops) {
    }

    public record RoleRequest(
            @NotBlank @Pattern(regexp = "^[A-Za-z][A-Za-z0-9 _-]{1,49}$",
                    message = "2-50 letters, digits, spaces, _ or -; must start with a letter") String name,
            @Size(max = 255) String description,
            List<@Size(max = 64) String> permissions) {
    }

    public record PermissionsRequest(@NotNull List<@Size(max = 64) String> permissions) {
    }

    public record RoleResponse(String id, String name, String type, String description, List<String> permissions,
                               boolean editable, boolean assignableByYou) {
    }

    public record PermissionResponse(String code, String group, String description) {
    }

    /** {@code POST /internal/v1/users/access/validate}; the tenant comes from X-Tenant-Id. */
    public record AccessValidationRequest(@NotBlank @Size(max = 36) String userId, @Size(max = 64) String shopId,
                                          @Size(max = 64) String permission) {
    }

    public record AccessValidationResponse(boolean allowed, String reason, String status, List<String> roles,
                                           List<String> permissions, List<String> shopIds) {
    }

    static <T> Set<T> merge(T single, List<T> many) {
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
