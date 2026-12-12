package com.smartbill.product.repository;

import com.smartbill.product.domain.CatalogStatus;
import com.smartbill.product.domain.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CategoryRepository extends JpaRepository<Category, UUID> {

    @Query("""
            select c from Category c
            where lower(c.name) = lower(:name)
              and ((:parentId is null and c.parentId is null) or c.parentId = :parentId)
              and c.status = com.smartbill.product.domain.CatalogStatus.ACTIVE""")
    List<Category> findActiveByNameAndParent(@Param("name") String name, @Param("parentId") UUID parentId);

    List<Category> findByStatusOrderByName(CatalogStatus status);

    List<Category> findAllByOrderByName();

    boolean existsByParentIdAndStatus(UUID parentId, CatalogStatus status);

    Optional<Category> findFirstByNameIgnoreCaseAndStatus(String name, CatalogStatus status);
}
