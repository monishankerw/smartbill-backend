package com.smartbill.inventory.repository;

import com.smartbill.inventory.domain.ShopInfo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ShopInfoRepository extends JpaRepository<ShopInfo, UUID> {
}
