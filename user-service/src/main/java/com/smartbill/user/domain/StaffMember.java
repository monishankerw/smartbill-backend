package com.smartbill.user.domain;

import com.smartbill.common.entity.TenantEntity;
import com.smartbill.common.security.SmartBillRole;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * A person working for a tenant: their roles and the shops they may act in. The ID is the user ID
 * used by the auth service (the JWT subject).
 */
@Entity
@Table(name = "staff_members")
public class StaffMember extends TenantEntity {

    @Column(name = "full_name", length = 120, nullable = false)
    private String fullName;

    @Column(name = "email", length = 254, nullable = false)
    private String email;

    @Column(name = "phone", length = 16)
    private String phone;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", length = 16, nullable = false)
    private StaffStatus status;

    @Column(name = "status_reason", length = 255)
    private String statusReason;

    @Column(name = "invited_by", length = 64)
    private String invitedBy;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "staff_roles", joinColumns = @JoinColumn(name = "staff_id"))
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "role", length = 32, nullable = false)
    private Set<SmartBillRole> roles = new LinkedHashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "staff_custom_roles", joinColumns = @JoinColumn(name = "staff_id"))
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "role_id", length = 36, nullable = false)
    private Set<UUID> customRoleIds = new LinkedHashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "staff_shops", joinColumns = @JoinColumn(name = "staff_id"))
    @Column(name = "shop_id", length = 64, nullable = false)
    private Set<String> shopIds = new LinkedHashSet<>();

    protected StaffMember() {
    }

    public StaffMember(UUID userId, String fullName, String email, String phone, StaffStatus status,
                       Set<SmartBillRole> roles, Set<String> shopIds, String invitedBy) {
        assignId(userId);
        this.fullName = fullName;
        this.email = email;
        this.phone = phone;
        this.status = status;
        this.roles.addAll(roles);
        this.shopIds.addAll(shopIds);
        this.invitedBy = invitedBy;
    }

    public boolean isOwner() {
        return roles.contains(SmartBillRole.SHOP_OWNER) || roles.contains(SmartBillRole.SUPER_ADMIN);
    }

    /** Active for authorisation purposes: may sign in once the invitation is accepted. */
    public boolean isEnabled() {
        return status == StaffStatus.ACTIVE || status == StaffStatus.INVITED;
    }

    public Optional<SmartBillRole> primaryRole() {
        return roles.stream().min(Comparator.naturalOrder());
    }

    public void rename(String fullName, String phone) {
        this.fullName = fullName;
        this.phone = phone;
    }

    public void replaceRoles(Set<SmartBillRole> newRoles) {
        roles.clear();
        roles.addAll(newRoles);
    }

    public void replaceShops(Set<String> newShops) {
        shopIds.clear();
        shopIds.addAll(newShops);
    }

    public void replaceCustomRoles(Set<UUID> roleIds) {
        customRoleIds.clear();
        customRoleIds.addAll(roleIds);
    }

    public Set<UUID> getCustomRoleIds() {
        return Set.copyOf(customRoleIds);
    }

    public boolean addShop(String shopId) {
        return shopIds.add(shopId);
    }

    public boolean removeShop(String shopId) {
        return shopIds.remove(shopId);
    }

    public void setStatus(StaffStatus status, String reason) {
        this.status = status;
        this.statusReason = reason;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public StaffStatus getStatus() {
        return status;
    }

    public String getStatusReason() {
        return statusReason;
    }

    public String getInvitedBy() {
        return invitedBy;
    }

    public Set<SmartBillRole> getRoles() {
        return Set.copyOf(roles);
    }

    public Set<String> getShopIds() {
        return Set.copyOf(shopIds);
    }
}
