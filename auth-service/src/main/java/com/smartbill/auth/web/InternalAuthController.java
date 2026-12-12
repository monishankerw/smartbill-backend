package com.smartbill.auth.web;

import com.smartbill.auth.events.AuthEvents;
import com.smartbill.auth.service.StaffAccountService;
import com.smartbill.auth.service.StaffAccountService.ProvisionOutcome;
import com.smartbill.auth.web.dto.AuthDtos;
import com.smartbill.common.dto.ApiResponse;
import com.smartbill.common.exception.DuplicateResourceException;
import com.smartbill.common.tenant.TenantContext;
import com.smartbill.common.util.DateTimeUtils;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Backend-only endpoints ({@link com.smartbill.common.security.InternalApi}): service token with
 * {@code internal.write}, tenant in {@code X-Tenant-Id}. Never routed by the gateway.
 */
@RestController
@RequestMapping("/internal/v1/auth")
public class InternalAuthController {

    private final StaffAccountService staffAccounts;

    public InternalAuthController(StaffAccountService staffAccounts) {
        this.staffAccounts = staffAccounts;
    }

    /**
     * Synchronous alternative to the {@code user.staff-invited} event: creates (or re-invites) a
     * staff login. 201 created, 200 re-issued or already active, 409 if the e-mail is taken.
     */
    @PostMapping("/accounts")
    public ResponseEntity<ApiResponse<Map<String, String>>> createAccount(
            @Valid @RequestBody AuthDtos.CreateAccountRequest request) {
        String tenantId = TenantContext.requireTenantId();
        ProvisionOutcome outcome = staffAccounts.provision(new AuthEvents.StaffInvited(request.userId(), tenantId,
                request.name(), request.email(), request.phone(), orEmpty(request.roles()), orEmpty(request.shopIds()),
                orEmpty(request.customPermissions()), TenantContext.require().userId(), DateTimeUtils.nowUtc()));
        if (outcome == ProvisionOutcome.EMAIL_TAKEN) {
            throw new DuplicateResourceException("An account with this email already exists");
        }
        HttpStatus status = outcome == ProvisionOutcome.CREATED ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(ApiResponse.success(
                Map.of("userId", request.userId(), "outcome", outcome.name())));
    }

    @PostMapping("/accounts/{id}/revoke-sessions")
    public ApiResponse<Map<String, Integer>> revokeSessions(@PathVariable UUID id) {
        int revoked = staffAccounts.revokeSessions(id, TenantContext.requireTenantId());
        return ApiResponse.success(Map.of("revoked", revoked));
    }

    private static List<String> orEmpty(List<String> values) {
        return values == null ? List.of() : values;
    }
}
