package com.smartbill.user.repository;

import com.smartbill.user.domain.KnownShop;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface KnownShopRepository extends JpaRepository<KnownShop, UUID> {

    List<KnownShop> findByActiveTrue();
}
