package com.smartbill.user.web;

import com.smartbill.common.dto.ApiResponse;
import com.smartbill.common.dto.PaginatedResponse;
import com.smartbill.common.security.SmartBillRole;
import com.smartbill.user.domain.StaffStatus;
import com.smartbill.user.service.StaffService;
import com.smartbill.user.web.dto.StaffDtos;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Staff users of the caller's tenant ({@code /api/v1/users}, per the API catalog). */
@RestController
@RequestMapping("/api/v1/users")
public class StaffController {

    private final StaffService staff;

    public StaffController(StaffService staff) {
        this.staff = staff;
    }

    /** Invites a staff member (no password: they receive a set-password link). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('user:manage')")
    public ApiResponse<StaffDtos.StaffResponse> create(@Valid @RequestBody StaffDtos.CreateStaffRequest request) {
        return ApiResponse.success(staff.invite(request), "Invitation sent");
    }

    @GetMapping
    @PreAuthorize("hasAuthority('user:manage')")
    public ApiResponse<PaginatedResponse<StaffDtos.StaffResponse>> list(
            @RequestParam(required = false) String q, @RequestParam(required = false) SmartBillRole role,
            @RequestParam(required = false) StaffStatus status, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(staff.list(q, role, status, page, size));
    }

    @GetMapping("/me")
    public ApiResponse<StaffDtos.StaffResponse> me() {
        return ApiResponse.success(staff.me());
    }

    @PutMapping("/me")
    public ApiResponse<StaffDtos.StaffResponse> updateMe(@Valid @RequestBody StaffDtos.UpdateProfileRequest request) {
        return ApiResponse.success(staff.updateMe(request), "Profile updated");
    }

    @GetMapping("/{id}")
    public ApiResponse<StaffDtos.StaffResponse> get(@PathVariable UUID id) {
        return ApiResponse.success(staff.get(id));
    }

    @PutMapping("/{id}")
    public ApiResponse<StaffDtos.StaffResponse> update(@PathVariable UUID id,
                                                       @Valid @RequestBody StaffDtos.UpdateStaffRequest request) {
        return ApiResponse.success(staff.update(id, request), "Saved");
    }

    /** {@code {"status":"ACTIVE"|"DISABLED"}}; deactivation revokes the user's sessions. */
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('user:manage')")
    public ApiResponse<StaffDtos.StaffResponse> changeStatus(@PathVariable UUID id,
                                                             @Valid @RequestBody StaffDtos.StatusRequest request) {
        return ApiResponse.success(staff.setStatus(id, request.status()), "Status changed");
    }

    @GetMapping("/{id}/shops")
    public ApiResponse<StaffDtos.UserShopsResponse> shops(@PathVariable UUID id) {
        return ApiResponse.success(staff.shopsOf(id));
    }

    @PutMapping("/{id}/shops")
    @PreAuthorize("hasAuthority('user:manage')")
    public ApiResponse<StaffDtos.UserShopsResponse> assignShops(@PathVariable UUID id,
                                                                @Valid @RequestBody StaffDtos.AssignShopsRequest request) {
        return ApiResponse.success(staff.assignShops(id, request), "Shops assigned");
    }

    @GetMapping("/{id}/roles")
    public ApiResponse<StaffDtos.UserRolesResponse> roles(@PathVariable UUID id) {
        return ApiResponse.success(staff.rolesOf(id));
    }

    @PutMapping("/{id}/roles")
    @PreAuthorize("hasAuthority('user:manage')")
    public ApiResponse<StaffDtos.UserRolesResponse> assignRoles(@PathVariable UUID id,
                                                                @Valid @RequestBody StaffDtos.AssignRolesRequest request) {
        return ApiResponse.success(staff.assignRoles(id, request), "Roles assigned");
    }

    /** Extension: send the invitation link again. */
    @PostMapping("/{id}/resend-invitation")
    @PreAuthorize("hasAuthority('user:manage')")
    public ApiResponse<StaffDtos.StaffResponse> resendInvitation(@PathVariable UUID id) {
        return ApiResponse.success(staff.resendInvitation(id), "Invitation sent again");
    }
}
