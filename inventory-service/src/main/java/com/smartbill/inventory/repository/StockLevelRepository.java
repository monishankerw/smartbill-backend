package com.smartbill.inventory.repository;

import com.smartbill.inventory.domain.StockLevel;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Tenant-scoped (@TenantId). Writers lock rows with {@link #findForUpdate}. */
public interface StockLevelRepository extends JpaRepository<StockLevel, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from StockLevel s where s.shopId = :shopId and s.productId = :productId")
    Optional<StockLevel> findForUpdate(@Param("shopId") UUID shopId, @Param("productId") UUID productId);

    Optional<StockLevel> findByShopIdAndProductId(UUID shopId, UUID productId);

    List<StockLevel> findByProductId(UUID productId);

    /** {@code shops} null = all shops of the tenant. */
    @Query("""
            select s from StockLevel s, ProductInfo p
            where p.id = s.productId
              and (:allShops = true or s.shopId in :shops)
              and (:shopId is null or s.shopId = :shopId)
              and (:q is null or lower(p.name) like :q or lower(p.sku) like :q)""")
    Page<StockLevel> search(@Param("allShops") boolean allShops, @Param("shops") Collection<UUID> shops,
                            @Param("shopId") UUID shopId, @Param("q") String q, Pageable pageable);

    /** Available stock (on hand minus reserved) at or below the product's reorder level. */
    @Query("""
            select s from StockLevel s, ProductInfo p
            where p.id = s.productId and p.reorderLevel is not null and p.trackInventory = true
              and p.status <> 'ARCHIVED'
              and (s.onHand - s.reserved) <= p.reorderLevel
              and (:allShops = true or s.shopId in :shops)
              and (:shopId is null or s.shopId = :shopId)""")
    Page<StockLevel> lowStock(@Param("allShops") boolean allShops, @Param("shops") Collection<UUID> shops,
                              @Param("shopId") UUID shopId, Pageable pageable);
}
