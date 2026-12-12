package com.smartbill.common.tenant;

import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.exception.UnauthorizedException;

import java.util.Optional;

/**
 * Holds the verified {@link TenantPrincipal} for the current request thread.
 * Populated only by {@link com.smartbill.common.security.TenantContextFilter} from a validated
 * JWT, never from client-supplied headers or request bodies, and always cleared afterwards.
 * A plain (non-inheritable) ThreadLocal is used on purpose, so pooled threads never leak a tenant;
 * async work must pass the principal explicitly.
 */
public final class TenantContext {

    private static final ThreadLocal<TenantPrincipal> CURRENT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(TenantPrincipal principal) {
        if (principal == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(principal);
        }
    }

    public static Optional<TenantPrincipal> current() {
        return Optional.ofNullable(CURRENT.get());
    }

    public static TenantPrincipal require() {
        TenantPrincipal principal = CURRENT.get();
        if (principal == null) {
            throw new UnauthorizedException("No authenticated tenant context for this request");
        }
        return principal;
    }

    public static String requireTenantId() {
        String tenantId = require().tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw new UnauthorizedException(ErrorCode.INVALID_TOKEN, "Access token has no tenant");
        }
        return tenantId;
    }

    public static Optional<String> currentUserId() {
        return current().map(TenantPrincipal::userId);
    }

    public static void clear() {
        CURRENT.remove();
    }
}
