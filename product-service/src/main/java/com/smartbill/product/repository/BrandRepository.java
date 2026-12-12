package com.smartbill.product.repository;

import com.smartbill.product.domain.Brand;
import com.smartbill.product.domain.CatalogStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BrandRepository extends JpaRepository<Brand, UUID> {

    boolean existsByNameIgnoreCaseAndStatus(String name, CatalogStatus status);

    Optional<Brand> findFirstByNameIgnoreCaseAndStatus(String name, CatalogStatus status);

    List<Brand> findByStatusOrderByName(CatalogStatus status);

    List<Brand> findAllByOrderByName();
}
