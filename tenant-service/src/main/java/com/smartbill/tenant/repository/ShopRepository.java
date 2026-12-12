package com.smartbill.tenant.repository;

import com.smartbill.tenant.domain.Shop;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Every query is automatically restricted to the caller's tenant (@TenantId). */
public interface ShopRepository extends JpaRepository<Shop, UUID> {

    @Query("""
            select s from Shop s
            where (:q is null or lower(s.name) like :q or lower(s.code) like :q)
              and (:active is null or s.active = :active)""")
    Page<Shop> search(@Param("q") String q, @Param("active") Boolean active, Pageable pageable);

    @Query("""
            select s from Shop s
            where s.id in :ids
              and (:q is null or lower(s.name) like :q or lower(s.code) like :q)
              and (:active is null or s.active = :active)""")
    Page<Shop> searchWithin(@Param("ids") Collection<UUID> ids, @Param("q") String q, @Param("active") Boolean active,
                            Pageable pageable);

    Optional<Shop> findFirstByPrimaryTrue();

    List<Shop> findByActiveTrue();

    boolean existsByCode(String code);

    long countByActiveTrue();
}
