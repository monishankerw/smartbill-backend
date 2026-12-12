package com.smartbill.product.repository;

import com.smartbill.product.domain.CatalogStatus;
import com.smartbill.product.domain.Unit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UnitRepository extends JpaRepository<Unit, UUID> {

    boolean existsByCode(String code);

    Optional<Unit> findByCode(String code);

    List<Unit> findByStatusOrderByCode(CatalogStatus status);

    List<Unit> findAllByOrderByCode();

    long count();
}
