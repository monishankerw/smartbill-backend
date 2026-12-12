package com.smartbill.inventory.repository;

import com.smartbill.inventory.domain.MovementType;
import com.smartbill.inventory.domain.StockMovement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface StockMovementRepository extends JpaRepository<StockMovement, UUID> {

    @Query("""
            select m from StockMovement m
            where (:allShops = true or m.shopId in :shops)
              and (:shopId is null or m.shopId = :shopId)
              and (:productId is null or m.productId = :productId)
              and (:type is null or m.type = :type)
              and (cast(:from as timestamp) is null or m.createdAt >= :from)
              and (cast(:to as timestamp) is null or m.createdAt < :to)""")
    Page<StockMovement> search(@Param("allShops") boolean allShops, @Param("shops") Collection<UUID> shops,
                               @Param("shopId") UUID shopId, @Param("productId") UUID productId,
                               @Param("type") MovementType type, @Param("from") Instant from,
                               @Param("to") Instant to, Pageable pageable);

    boolean existsByShopIdAndProductId(UUID shopId, UUID productId);

    boolean existsByReferenceTypeAndReferenceId(String referenceType, String referenceId);

    List<StockMovement> findByReferenceTypeAndReferenceIdAndTypeOrderByCreatedAt(String referenceType, String referenceId,
                                                                               MovementType type);
}
