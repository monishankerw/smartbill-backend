package com.smartbill.common.tenant;

import com.smartbill.common.exception.UnauthorizedException;
import com.smartbill.common.security.SmartBillRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TenantContextTest {

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    void requireFailsWithoutContext() {
        assertThat(TenantContext.current()).isEmpty();
        assertThatThrownBy(TenantContext::require).isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(TenantContext::requireTenantId).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void holdsPrincipalPerThreadOnly() throws Exception {
        TenantContext.set(new TenantPrincipal("u1", "t1", Set.of(SmartBillRole.MANAGER), Set.of(), Set.of(), null));
        assertThat(TenantContext.requireTenantId()).isEqualTo("t1");
        assertThat(TenantContext.currentUserId()).contains("u1");
        assertThat(CompletableFuture.supplyAsync(() -> TenantContext.current().isPresent()).get())
                .as("other threads do not inherit the tenant").isFalse();
    }

    @Test
    void superAdminWithoutTenantCannotWriteTenantData() {
        TenantContext.set(new TenantPrincipal("root", null, Set.of(SmartBillRole.SUPER_ADMIN), null, null, null));
        assertThatThrownBy(TenantContext::requireTenantId).isInstanceOf(UnauthorizedException.class);
        TenantContext.set(null);
        assertThat(TenantContext.current()).isEmpty();
    }
}
