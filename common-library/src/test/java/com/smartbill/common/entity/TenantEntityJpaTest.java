package com.smartbill.common.entity;

import com.smartbill.common.exception.ForbiddenException;
import com.smartbill.common.exception.UnauthorizedException;
import com.smartbill.common.security.SmartBillRole;
import com.smartbill.common.tenant.TenantContext;
import com.smartbill.common.tenant.TenantPrincipal;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Table;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Verifies the mapped superclasses and @TenantId isolation against a real Hibernate + H2 schema. */
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:tenantentity;DB_CLOSE_DELAY=-1"
})
class TenantEntityJpaTest {

    @Entity
    @Table(name = "sample_records")
    public static class SampleRecord extends TenantEntity {
        private String label;

        protected SampleRecord() {
        }

        SampleRecord(String label) {
            this.label = label;
        }

        void setLabel(String label) {
            this.label = label;
        }

        String getLabel() {
            return label;
        }
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = TenantEntityJpaTest.class)
    static class JpaTestApplication {
    }

    @Autowired
    private EntityManager entityManager;
    @Autowired
    private TransactionTemplate tx;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        jdbc.update("delete from sample_records");
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    private static TenantPrincipal tenant(String tenantId, String userId) {
        return new TenantPrincipal(userId, tenantId, Set.of(), Set.of(), Set.of(), null);
    }

    /** Sets the context first, then opens the transaction (and so the Hibernate session). */
    private <T> T as(TenantPrincipal principal, Supplier<T> work) {
        return TenantContext.callAs(principal, () -> tx.execute(status -> work.get()));
    }

    private UUID insert(String tenantId, String label) {
        return as(tenant(tenantId, "user-1"), () -> {
            SampleRecord record = new SampleRecord(label);
            entityManager.persist(record);
            return record.getId();
        });
    }

    private long count(TenantPrincipal principal) {
        return as(principal, () -> entityManager
                .createQuery("select count(r) from TenantEntityJpaTest$SampleRecord r", Long.class).getSingleResult());
    }

    @Test
    void persistStampsTenantAuditColumnsAndVersion() {
        UUID id = insert("tenant-a", "first");
        SampleRecord stored = as(tenant("tenant-a", "user-1"), () -> entityManager.find(SampleRecord.class, id));
        assertThat(stored.getTenantId()).isEqualTo("tenant-a");
        assertThat(stored.getCreatedBy()).isEqualTo("user-1");
        assertThat(stored.getUpdatedAt()).isEqualTo(stored.getCreatedAt());
        assertThat(stored.getVersion()).isZero();
        assertThat(id.version()).isEqualTo(7);

        as(tenant("tenant-a", "user-2"), () -> {
            entityManager.find(SampleRecord.class, id).setLabel("changed");
            return null;
        });
        SampleRecord updated = as(tenant("tenant-a", "x"), () -> entityManager.find(SampleRecord.class, id));
        assertThat(updated.getUpdatedBy()).isEqualTo("user-2");
        assertThat(updated.getVersion()).isEqualTo(1L);
    }

    @Test
    void queriesAndFindAreScopedToTheSessionTenant() {
        UUID a1 = insert("tenant-a", "a1");
        insert("tenant-b", "b1");
        insert("tenant-b", "b2");

        assertThat(count(tenant("tenant-a", "u"))).isEqualTo(1L);
        assertThat(count(tenant("tenant-b", "u"))).isEqualTo(2L);
        assertThat(as(tenant("tenant-b", "u"), () -> entityManager.find(SampleRecord.class, a1)))
                .as("another tenant's row is invisible even by primary key").isNull();
        Long withoutContext = TenantContext.callAs(null, () -> tx.execute(s -> entityManager
                .createQuery("select count(r) from TenantEntityJpaTest$SampleRecord r", Long.class).getSingleResult()));
        assertThat(withoutContext).as("no tenant context sees nothing").isZero();
        assertThat(count(new TenantPrincipal("root", null, Set.of(SmartBillRole.SUPER_ADMIN), null, null, null)))
                .as("super admin sees all tenants").isEqualTo(3L);
    }

    @Test
    void bulkUpdatesOnlyTouchTheSessionTenant() {
        UUID a1 = insert("tenant-a", "a1");
        insert("tenant-b", "b1");
        int updated = as(tenant("tenant-b", "u"), () ->
                entityManager.createQuery("update TenantEntityJpaTest$SampleRecord r set r.label = 'hacked'").executeUpdate());
        assertThat(updated).isEqualTo(1);
        assertThat(jdbc.queryForObject("select label from sample_records where id = ?", String.class, a1.toString()))
                .isEqualTo("a1");
    }

    @Test
    void persistWithoutTenantContextFails() {
        assertThatThrownBy(() -> tx.execute(s -> {
            entityManager.persist(new SampleRecord("orphan"));
            return null;
        })).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void entityLoadedForOneTenantCannotBeWrittenUnderAnother() {
        UUID id = insert("tenant-a", "owned by a");
        assertThatThrownBy(() -> as(tenant("tenant-a", "u"), () -> {
            SampleRecord record = entityManager.find(SampleRecord.class, id);
            TenantContext.set(tenant("tenant-b", "intruder"));
            record.setLabel("tampered");
            entityManager.flush();
            return null;
        })).isInstanceOf(ForbiddenException.class);
    }
}
