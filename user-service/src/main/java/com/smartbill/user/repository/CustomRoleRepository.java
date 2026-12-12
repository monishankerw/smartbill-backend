package com.smartbill.user.repository;

import com.smartbill.user.domain.CustomRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CustomRoleRepository extends JpaRepository<CustomRole, UUID> {

    boolean existsByNameIgnoreCase(String name);
}
