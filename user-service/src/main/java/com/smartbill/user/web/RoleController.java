package com.smartbill.user.web;

import com.smartbill.common.dto.ApiResponse;
import com.smartbill.user.service.RoleService;
import com.smartbill.user.web.dto.StaffDtos;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Roles and permissions ({@code /api/v1/roles}, {@code /api/v1/permissions}). Owners manage custom roles. */
@RestController
@RequestMapping("/api/v1")
public class RoleController {

    private final RoleService roles;

    public RoleController(RoleService roles) {
        this.roles = roles;
    }

    @PostMapping("/roles")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('SHOP_OWNER')")
    public ApiResponse<StaffDtos.RoleResponse> create(@Valid @RequestBody StaffDtos.RoleRequest request) {
        return ApiResponse.success(roles.create(request), "Role created");
    }

    @GetMapping("/roles")
    public ApiResponse<List<StaffDtos.RoleResponse>> list() {
        return ApiResponse.success(roles.list());
    }

    @PutMapping("/roles/{id}")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    public ApiResponse<StaffDtos.RoleResponse> update(@PathVariable String id,
                                                      @Valid @RequestBody StaffDtos.RoleRequest request) {
        return ApiResponse.success(roles.update(id, request), "Role updated");
    }

    /** Deletes a custom role nobody holds (409 otherwise; system roles: 422). */
    @DeleteMapping("/roles/{id}")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    public ApiResponse<Void> delete(@PathVariable String id) {
        roles.delete(id);
        return ApiResponse.success(null, "Role deleted");
    }

    @PutMapping("/roles/{id}/permissions")
    @PreAuthorize("hasRole('SHOP_OWNER')")
    public ApiResponse<StaffDtos.RoleResponse> updatePermissions(@PathVariable String id,
                                                                 @Valid @RequestBody StaffDtos.PermissionsRequest request) {
        return ApiResponse.success(roles.updatePermissions(id, request), "Permissions updated");
    }

    @GetMapping("/permissions")
    public ApiResponse<List<StaffDtos.PermissionResponse>> permissions() {
        return ApiResponse.success(roles.permissions());
    }
}
