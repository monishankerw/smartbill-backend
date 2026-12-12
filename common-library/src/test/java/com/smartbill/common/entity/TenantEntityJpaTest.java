package com.smartbill.common.entity;

import com.smartbill.common.exception.ForbiddenException;
import com.smartbill.common.exception.UnauthorizedException;
import com.smartbill.common.tenant.TenantContext;
import com.smartbill.common.tenant.TenantPrincipal;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Table;
import org.hibernate.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Verifies the mapped superclasses against a real Hibernate + H2 schema. */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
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
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = TenantEntityJpaTest.class)
    static class JpaTestApplication {
    }

    @Autowired
    private EntityManager entityManager;

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    private static void actAs(String tenantId, String userId) {
        TenantContext.set(new TenantPrincipal(userId, tenantId, Set.of(), Set.of(), Set.of(), null));
    }

    @Test
    void persistStampsTenantAuditColumnsAndVersion() {
        actAs("tenant-a", "user-1");
        Instant before = Instant.now();
        SampleRecord record = new SampleRecord("first");
        entityManager.persist(record);
        entityManager.flush();

        assertThat(record.getId()).isNotNull();
        assertThat(record.getTenantId()).isEqualTo("tenant-a");
        assertThat(record.getCreatedBy()).isEqualTo("user-1");
        assertThat(record.getCreatedAt()).isAfterOrEqualTo(before.minusSeconds(1));
        assertThat(record.getUpdatedAt()).isEqualTo(record.getCreatedAt());
        assertThat(record.getVersion()).isZero();

        actAs("tenant-a", "user-2");
        record.setLabel("changed");
        entityManager.flush();
        assertThat(record.getUpdatedBy()).isEqualTo("user-2");
        assertThat(record.getVersion()).isEqualTo(1L);
    }

    @Test
    void persistWithoutTenantContextFails() {
        assertThatThrownBy(() -> entityManager.persist(new SampleRecord("orphan")))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void anotherTenantCannotModifyTheRow() {
        actAs("tenant-a", "user-1");
        SampleRecord record = new SampleRecord("owned by a");
        entityManager.persist(record);
        entityManager.flush();

        actAs("tenant-b", "intruder");
        record.setLabel("tampered");
        assertThatThrownBy(() -> entityManager.flush()).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void tenantFilterHidesOtherTenantsRows() {
        actAs("tenant-a", "u");
        entityManager.persist(new SampleRecord("a1"));
        actAs("tenant-b", "u");
        entityManager.persist(new SampleRecord("b1"));
        entityManager.persist(new SampleRecord("b2"));
        entityManager.flush();
        entityManager.clear();

        Session session = entityManager.unwrap(Session.class);
        session.enableFilter(TenantEntity.TENANT_FILTER).setParameter(TenantEntity.TENANT_PARAMETER, "tenant-b");
        long visible = entityManager.createQuery("select count(r) from TenantEntityJpaTest$SampleRecord r", Long.class)
                .getSingleResult();
        assertThat(visible).isEqualTo(2L);
        session.disableFilter(TenantEntity.TENANT_FILTER);
    }
}
