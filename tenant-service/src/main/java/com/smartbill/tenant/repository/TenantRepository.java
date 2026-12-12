package com.smartbill.tenant.repository;

import com.smartbill.tenant.domain.Tenant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

/** Tenants are not tenant-scoped rows: callers must only ever load the caller's own tenant ID. */
public interface TenantRepository extends JpaRepository<Tenant, UUID> {

    @Query("""
            select t from Tenant t
            where :q is null or lower(t.businessName) like :q or lower(t.email) like :q or t.gstin like :q""")
    Page<Tenant> search(@Param("q") String q, Pageable pageable);
}
