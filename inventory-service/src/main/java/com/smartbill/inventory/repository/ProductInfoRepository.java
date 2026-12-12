package com.smartbill.inventory.repository;

import com.smartbill.inventory.domain.ProductInfo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ProductInfoRepository extends JpaRepository<ProductInfo, UUID> {
}
