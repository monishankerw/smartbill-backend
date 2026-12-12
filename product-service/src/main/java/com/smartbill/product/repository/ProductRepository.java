package com.smartbill.product.repository;

import com.smartbill.product.domain.Product;
import com.smartbill.product.domain.ProductStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Every query is restricted to the caller's tenant by Hibernate (@TenantId). */
public interface ProductRepository extends JpaRepository<Product, UUID> {

    @Query("""
            select p from Product p
            where (:q is null or lower(p.name) like :q or lower(p.sku) like :q or p.barcode like :q)
              and (:categoryId is null or p.categoryId = :categoryId)
              and (:brandId is null or p.brandId = :brandId)
              and ((:status is null and p.status <> com.smartbill.product.domain.ProductStatus.ARCHIVED)
                   or p.status = :status)""")
    Page<Product> list(@Param("q") String q, @Param("categoryId") UUID categoryId, @Param("brandId") UUID brandId,
                       @Param("status") ProductStatus status, Pageable pageable);

    /** POS search: active products by name fragment, SKU or barcode. */
    @Query("""
            select p from Product p
            where p.status = com.smartbill.product.domain.ProductStatus.ACTIVE
              and (lower(p.name) like :contains or p.sku like :prefix or p.barcode = :exact or p.sku = :exact)""")
    Page<Product> search(@Param("contains") String contains, @Param("prefix") String prefix,
                         @Param("exact") String exact, Pageable pageable);

    Optional<Product> findBySku(String sku);

    Optional<Product> findByBarcode(String barcode);

    boolean existsBySku(String sku);

    boolean existsByBarcodeAndIdNot(String barcode, UUID id);

    boolean existsByBarcode(String barcode);

    List<Product> findByIdIn(Collection<UUID> ids);

    boolean existsByCategoryIdAndStatusNot(UUID categoryId, ProductStatus status);

    boolean existsByBrandIdAndStatusNot(UUID brandId, ProductStatus status);

    boolean existsByUnitIdAndStatusNot(UUID unitId, ProductStatus status);
}
