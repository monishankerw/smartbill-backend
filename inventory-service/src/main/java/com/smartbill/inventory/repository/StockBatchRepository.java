package com.smartbill.inventory.repository;

import com.smartbill.inventory.domain.StockBatch;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StockBatchRepository extends JpaRepository<StockBatch, UUID> {

    /** Batches with stock, earliest expiry first (no expiry last): the FEFO consumption order. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select b from StockBatch b
            where b.shopId = :shopId and b.productId = :productId and b.quantity > 0
            order by case when b.expiryDate is null then 1 else 0 end, b.expiryDate, b.createdAt""")
    List<StockBatch> findForUpdate(@Param("shopId") UUID shopId, @Param("productId") UUID productId);

    Optional<StockBatch> findByShopIdAndProductIdAndBatchNo(UUID shopId, UUID productId, String batchNo);

    @Query("""
            select b from StockBatch b
            where b.quantity > 0
              and (:allShops = true or b.shopId in :shops)
              and (:shopId is null or b.shopId = :shopId)
              and (:productId is null or b.productId = :productId)
              and (cast(:fromDate as date) is null or b.expiryDate >= :fromDate)
              and (cast(:toDate as date) is null or b.expiryDate <= :toDate)""")
    Page<StockBatch> search(@Param("allShops") boolean allShops, @Param("shops") Collection<UUID> shops,
                            @Param("shopId") UUID shopId, @Param("productId") UUID productId,
                            @Param("fromDate") LocalDate fromDate, @Param("toDate") LocalDate toDate, Pageable pageable);
}
