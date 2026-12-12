package com.smartbill.user.repository;

import com.smartbill.common.security.SmartBillRole;
import com.smartbill.user.domain.StaffMember;
import com.smartbill.user.domain.StaffStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Tenant-scoped automatically (@TenantId). */
public interface StaffMemberRepository extends JpaRepository<StaffMember, UUID> {

    @Query(value = """
            select s from StaffMember s
            where (:q is null or lower(s.fullName) like :q or lower(s.email) like :q)
              and (:role is null or :role member of s.roles)
              and (:status is null or s.status = :status)""")
    Page<StaffMember> search(@Param("q") String q, @Param("role") SmartBillRole role,
                             @Param("status") StaffStatus status, Pageable pageable);

    /** Staff sharing at least one of {@code shopIds} with the caller, plus the caller. */
    @Query(value = """
            select s from StaffMember s
            where (s.id = :self or exists (select 1 from StaffMember x join x.shopIds sh
                                           where x = s and sh in :shopIds))
              and (:q is null or lower(s.fullName) like :q or lower(s.email) like :q)
              and (:role is null or :role member of s.roles)
              and (:status is null or s.status = :status)""")
    Page<StaffMember> searchInShops(@Param("self") UUID self, @Param("shopIds") Collection<String> shopIds,
                                    @Param("q") String q, @Param("role") SmartBillRole role,
                                    @Param("status") StaffStatus status, Pageable pageable);

    boolean existsByEmail(String email);

    @Query("select s from StaffMember s where :role member of s.roles")
    List<StaffMember> findByRole(@Param("role") SmartBillRole role);

    @Query("select s from StaffMember s where :roleId member of s.customRoleIds")
    List<StaffMember> findByCustomRole(@Param("roleId") UUID roleId);

    @Query("select count(s) > 0 from StaffMember s where :roleId member of s.customRoleIds")
    boolean isCustomRoleInUse(@Param("roleId") UUID roleId);

    @Query("select s from StaffMember s where :shopId member of s.shopIds")
    List<StaffMember> findByShop(@Param("shopId") String shopId);
}
