package com.smartbill.user.web;

import com.smartbill.common.dto.ApiResponse;
import com.smartbill.user.service.StaffService;
import com.smartbill.user.web.dto.StaffDtos;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Backend-only: fresh access checks for other services (service token; tenant in X-Tenant-Id). */
@RestController
@RequestMapping("/internal/v1/users")
public class InternalUserController {

    private final StaffService staff;

    public InternalUserController(StaffService staff) {
        this.staff = staff;
    }

    @PostMapping("/access/validate")
    public ApiResponse<StaffDtos.AccessValidationResponse> validate(
            @Valid @RequestBody StaffDtos.AccessValidationRequest request) {
        return ApiResponse.success(staff.validateAccess(request));
    }
}
