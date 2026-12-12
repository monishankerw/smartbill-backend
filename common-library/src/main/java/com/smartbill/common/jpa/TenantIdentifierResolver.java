package com.smartbill.common.jpa;

import com.smartbill.common.tenant.TenantContext;
import com.smartbill.common.tenant.TenantPrincipal;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;

/**
 * Tells Hibernate which tenant a new session belongs to, from the verified {@link TenantContext}.
 * <ul>
 *   <li>A tenant user (or a consumer acting for a tenant) gets that tenant.</li>
 *   <li>A SUPER_ADMIN without a tenant gets the root identifier and sees every tenant.</li>
 *   <li>No context gets {@link #NO_TENANT}, which matches no row (fail closed).</li>
 * </ul>
 */
public class TenantIdentifierResolver implements CurrentTenantIdentifierResolver<String> {

    public static final String ROOT = "__root__";
    public static final String NO_TENANT = "__no_tenant__";

    @Override
    public String resolveCurrentTenantIdentifier() {
        return TenantContext.current().map(TenantIdentifierResolver::identifierFor).orElse(NO_TENANT);
    }

    private static String identifierFor(TenantPrincipal principal) {
        if (principal.tenantId() != null && !principal.tenantId().isBlank()) {
            return principal.tenantId();
        }
        return principal.isSuperAdmin() ? ROOT : NO_TENANT;
    }

    @Override
    public boolean validateExistingCurrentSessions() {
        return false;
    }

    @Override
    public boolean isRoot(String tenantId) {
        return ROOT.equals(tenantId);
    }
}
