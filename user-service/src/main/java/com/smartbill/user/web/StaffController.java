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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Staff users of the caller's tenant ({@code /api/v1/users}) and the role catalogue. */
@RestController
@RequestMapping("/api/v1")
public class StaffController {

    private final StaffService staff;

    public StaffController(StaffService staff) {
        this.staff = staff;
    }

    @GetMapping("/users")
    @PreAuthorize("hasAuthority('user:manage')")
    public ApiResponse<PaginatedResponse<StaffDtos.StaffResponse>> list(
            @RequestParam(required = false) String q, @RequestParam(required = false) SmartBillRole role,
            @RequestParam(required = false) StaffStatus status, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(staff.list(q, role, status, page, size));
    }

    @GetMapping("/users/me")
    public ApiResponse<StaffDtos.StaffResponse> me() {
        return ApiResponse.success(staff.me());
    }

    @GetMapping("/users/{id}")
    public ApiResponse<StaffDtos.StaffResponse> get(@PathVariable UUID id) {
        return ApiResponse.success(staff.get(id));
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('user:manage')")
    public ApiResponse<StaffDtos.StaffResponse> invite(@Valid @RequestBody StaffDtos.CreateStaffRequest request) {
        return ApiResponse.success(staff.invite(request), "Invitation sent");
    }

    @PatchMapping("/users/{id}")
    public ApiResponse<StaffDtos.StaffResponse> update(@PathVariable UUID id,
                                                       @Valid @RequestBody StaffDtos.UpdateStaffRequest request) {
        return ApiResponse.success(staff.update(id, request), "Saved");
    }

    /** Deactivates the user (soft delete); the auth service revokes their sessions. */
    @DeleteMapping("/users/{id}")
    @PreAuthorize("hasAuthority('user:manage')")
    public ApiResponse<StaffDtos.StaffResponse> deactivate(@PathVariable UUID id) {
        return ApiResponse.success(staff.setActive(id, false), "User deactivated");
    }

    @PostMapping("/users/{id}/activate")
    @PreAuthorize("hasAuthority('user:manage')")
    public ApiResponse<StaffDtos.StaffResponse> activate(@PathVariable UUID id) {
        return ApiResponse.success(staff.setActive(id, true), "User activated");
    }

    @PostMapping("/users/{id}/resend-invitation")
    @PreAuthorize("hasAuthority('user:manage')")
    public ApiResponse<StaffDtos.StaffResponse> resendInvitation(@PathVariable UUID id) {
        return ApiResponse.success(staff.resendInvitation(id), "Invitation sent again");
    }

    @GetMapping("/roles")
    public ApiResponse<List<StaffDtos.RoleResponse>> roles() {
        return ApiResponse.success(staff.roles());
    }
}
