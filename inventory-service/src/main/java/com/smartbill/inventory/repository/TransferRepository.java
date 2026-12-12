package com.smartbill.inventory.repository;

import com.smartbill.inventory.domain.StockTransfer;
import com.smartbill.inventory.domain.TransferStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface TransferRepository extends JpaRepository<StockTransfer, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from StockTransfer t where t.id = :id")
    Optional<StockTransfer> findForUpdate(@Param("id") UUID id);

    @Query("""
            select t from StockTransfer t
            where (:allShops = true or t.fromShopId in :shops or t.toShopId in :shops)
              and (:shopId is null or t.fromShopId = :shopId or t.toShopId = :shopId)
              and (:status is null or t.status = :status)""")
    Page<StockTransfer> search(@Param("allShops") boolean allShops, @Param("shops") Collection<UUID> shops,
                               @Param("shopId") UUID shopId, @Param("status") TransferStatus status, Pageable pageable);
}
