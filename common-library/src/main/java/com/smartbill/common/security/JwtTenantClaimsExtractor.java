package com.smartbill.common.security;

import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.exception.ForbiddenException;
import com.smartbill.common.exception.UnauthorizedException;
import com.smartbill.common.tenant.TenantPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Turns the claims of an already-verified JWT into a {@link TenantPrincipal}.
 * The tenant always comes from the {@code tenant_id} claim. The optional {@code X-Shop-Id}
 * header only selects among the shops the token itself grants.
 */
public final class JwtTenantClaimsExtractor {

    private static final Logger log = LoggerFactory.getLogger(JwtTenantClaimsExtractor.class);

    private JwtTenantClaimsExtractor() {
    }

    public static TenantPrincipal extract(Map<String, Object> claims, String requestedShopId) {
        if (claims == null) {
            throw new UnauthorizedException(ErrorCode.INVALID_TOKEN, "Access token has no claims");
        }
        String userId = asText(claims.get(JwtClaimNames.SUBJECT));
        if (userId == null) {
            throw new UnauthorizedException(ErrorCode.INVALID_TOKEN, "Access token has no subject");
        }

        Set<SmartBillRole> roles = EnumSet.noneOf(SmartBillRole.class);
        for (String raw : asStrings(claims.get(JwtClaimNames.ROLES))) {
            SmartBillRole.parse(raw).ifPresentOrElse(roles::add,
                    () -> log.warn("Ignoring unknown role '{}' in token for user {}", raw, userId));
        }

        String tenantId = asText(claims.get(JwtClaimNames.TENANT_ID));
        if (tenantId == null && !roles.contains(SmartBillRole.SUPER_ADMIN)) {
            throw new UnauthorizedException(ErrorCode.INVALID_TOKEN, "Access token has no tenant");
        }

        Set<String> permissions = asStrings(claims.get(JwtClaimNames.PERMISSIONS));
        Set<String> shopIds = asStrings(claims.get(JwtClaimNames.SHOP_IDS));

        String activeShopId = null;
        String requested = requestedShopId == null ? null : requestedShopId.trim();
        if (requested != null && !requested.isEmpty()) {
            boolean allowed = roles.contains(SmartBillRole.SUPER_ADMIN) || shopIds.contains(requested);
            if (!allowed) {
                throw new ForbiddenException(ErrorCode.SHOP_ACCESS_DENIED, "You do not have access to shop " + requested);
            }
            activeShopId = requested;
        } else if (shopIds.size() == 1) {
            activeShopId = shopIds.iterator().next();
        }

        return new TenantPrincipal(userId, tenantId, roles, permissions, shopIds, activeShopId);
    }

    private static String asText(Object value) {
        if (value == null) {
            return null;
        }
        String text = value.toString().trim();
        return text.isEmpty() ? null : text;
    }

    /** Accepts a JSON array claim or a space/comma separated string claim. */
    private static Set<String> asStrings(Object value) {
        Set<String> result = new LinkedHashSet<>();
        if (value instanceof Collection<?> collection) {
            for (Object item : collection) {
                String text = asText(item);
                if (text != null) {
                    result.add(text);
                }
            }
        } else if (value != null) {
            for (String part : value.toString().split("[\\s,]+")) {
                if (!part.isBlank()) {
                    result.add(part.trim());
                }
            }
        }
        return result;
    }
}
