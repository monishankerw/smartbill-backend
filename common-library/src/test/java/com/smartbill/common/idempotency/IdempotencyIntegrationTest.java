package com.smartbill.common.idempotency;

import com.smartbill.common.exception.BusinessException;
import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.common.tenant.TenantContext;
import com.smartbill.common.tenant.TenantPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:idem;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:db/smartbill-common/idempotency_keys.sql",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.properties.hibernate.type.preferred_instant_jdbc_type=TIMESTAMP",
        "smartbill.idempotency.enabled=true"
})
class IdempotencyIntegrationTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApp {
    }

    record Echo(String value, int call) {
    }

    @Autowired
    private IdempotencyService idempotency;

    private final AtomicInteger calls = new AtomicInteger();

    @BeforeEach
    void tenant() {
        TenantContext.set(new TenantPrincipal("u1", "tenant-" + UUID.randomUUID(), null, null, null, null));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    private IdempotencyService.Result<Echo> run(String key, Object body) {
        return idempotency.execute(key, "test.echo", body, Echo.class, () -> new Echo("ok", calls.incrementAndGet()));
    }

    @Test
    void sameKeyAndBodyRunsOnceAndReplays() {
        IdempotencyService.Result<Echo> first = run("key-00000001", Map.of("qty", 1));
        IdempotencyService.Result<Echo> second = run("key-00000001", Map.of("qty", 1));
        assertThat(first.replayed()).isFalse();
        assertThat(second.replayed()).isTrue();
        assertThat(second.value()).isEqualTo(first.value());
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void sameKeyWithDifferentBodyIsRejected() {
        run("key-00000002", Map.of("qty", 1));
        assertThatThrownBy(() -> run("key-00000002", Map.of("qty", 2)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.IDEMPOTENCY_KEY_REUSED);
    }

    @Test
    void clientErrorsAreRememberedButServerErrorsReleaseTheKey() {
        assertThatThrownBy(() -> idempotency.execute("key-00000003", "test.echo", Map.of(), Echo.class, () -> {
            calls.incrementAndGet();
            throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK, "Only 2 left");
        })).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> run("key-00000003", Map.of()))
                .isInstanceOf(IdempotencyService.ReplayedException.class)
                .hasMessage("Only 2 left")
                .extracting("errorCode").isEqualTo(ErrorCode.INSUFFICIENT_STOCK);

        assertThatThrownBy(() -> idempotency.execute("key-00000004", "test.echo", Map.of(), Echo.class, () -> {
            throw new IllegalStateException("database down");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(run("key-00000004", Map.of()).replayed()).as("released key can be retried").isFalse();
        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    void keysAreScopedPerTenantAndValidated() {
        run("key-00000005", Map.of());
        TenantContext.set(new TenantPrincipal("u2", "other-tenant-" + UUID.randomUUID(), null, null, null, null));
        assertThat(run("key-00000005", Map.of()).replayed()).isFalse();
        assertThatThrownBy(() -> run("short", Map.of())).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> run(null, Map.of())).isInstanceOf(ValidationException.class);
    }
}
