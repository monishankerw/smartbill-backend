package com.smartbill.tenant.repository;

import com.smartbill.tenant.domain.TenantSetting;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface TenantSettingRepository extends JpaRepository<TenantSetting, UUID> {

    Optional<TenantSetting> findByKey(String key);
}
