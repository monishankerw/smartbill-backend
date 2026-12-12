package com.smartbill.common.security;

import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.exception.ForbiddenException;
import com.smartbill.common.exception.UnauthorizedException;
import com.smartbill.common.tenant.TenantPrincipal;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTenantClaimsExtractorTest {

    private static Map<String, Object> claims() {
        return Map.of(
                "sub", "user-1",
                "tenant_id", "tenant-a",
                "roles", List.of("SHOP_OWNER", "ROLE_MANAGER", "NOT_A_ROLE"),
                "permissions", "invoice:create invoice:read",
                "shop_ids", List.of("shop-1", "shop-2"));
    }

    @Test
    void buildsPrincipalFromVerifiedClaims() {
        TenantPrincipal principal = JwtTenantClaimsExtractor.extract(claims(), "shop-2");

        assertThat(principal.userId()).isEqualTo("user-1");
        assertThat(principal.tenantId()).isEqualTo("tenant-a");
        assertThat(principal.roles()).containsExactlyInAnyOrder(SmartBillRole.SHOP_OWNER, SmartBillRole.MANAGER);
        assertThat(principal.permissions()).containsExactlyInAnyOrder("invoice:create", "invoice:read");
        assertThat(principal.shopIds()).containsExactlyInAnyOrder("shop-1", "shop-2");
        assertThat(principal.activeShopId()).isEqualTo("shop-2");
        assertThat(principal.canAccessShop("shop-1")).isTrue();
        assertThat(principal.canAccessShop("shop-9")).isFalse();
    }

    @Test
    void rejectsShopNotGrantedByToken() {
        assertThatThrownBy(() -> JwtTenantClaimsExtractor.extract(claims(), "shop-of-another-tenant"))
                .isInstanceOf(ForbiddenException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.SHOP_ACCESS_DENIED);
    }

    @Test
    void picksTheOnlyShopWhenNoneRequested() {
        Map<String, Object> single = Map.of("sub", "u", "tenant_id", "t", "roles", List.of("CASHIER"),
                "shop_ids", List.of("only-shop"));
        assertThat(JwtTenantClaimsExtractor.extract(single, null).activeShopId()).isEqualTo("only-shop");
        assertThat(JwtTenantClaimsExtractor.extract(claims(), " ").activeShopId()).isNull();
    }

    @Test
    void requiresSubjectAndTenant() {
        assertThatThrownBy(() -> JwtTenantClaimsExtractor.extract(Map.of("tenant_id", "t"), null))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> JwtTenantClaimsExtractor.extract(Map.of("sub", "u", "roles", List.of("MANAGER")), null))
                .isInstanceOf(UnauthorizedException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_TOKEN);
        assertThatThrownBy(() -> JwtTenantClaimsExtractor.extract(null, null))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void superAdminNeedsNoTenantAndMayPickAnyShop() {
        TenantPrincipal admin = JwtTenantClaimsExtractor.extract(
                Map.of("sub", "root", "roles", List.of("SUPER_ADMIN")), "any-shop");
        assertThat(admin.tenantId()).isNull();
        assertThat(admin.isSuperAdmin()).isTrue();
        assertThat(admin.activeShopId()).isEqualTo("any-shop");
    }

    @Test
    void roleParsing() {
        assertThat(SmartBillRole.parse("role_cashier")).contains(SmartBillRole.CASHIER);
        assertThat(SmartBillRole.parse("")).isEmpty();
        assertThat(SmartBillRole.INVENTORY_MANAGER.authority()).isEqualTo("ROLE_INVENTORY_MANAGER");
    }
}
