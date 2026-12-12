package com.smartbill.auth.domain;

import com.smartbill.common.entity.BaseEntity;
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

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Credentials and access summary of one person. The user ID is shared with every other service
 * (it is the JWT subject). Accounts span tenants, so this is not a TenantEntity: login looks a user
 * up by e-mail before any tenant is known.
 */
@Entity
@Table(name = "auth_users")
public class UserAccount extends BaseEntity {

    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    @Column(name = "email", length = 254, nullable = false, unique = true)
    private String email;

    @Column(name = "phone", length = 16)
    private String phone;

    @Column(name = "full_name", length = 120, nullable = false)
    private String fullName;

    @Column(name = "password_hash", length = 255, nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", length = 16, nullable = false)
    private UserStatus status;

    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified;

    @Column(name = "failed_login_attempts", nullable = false)
    private int failedLoginAttempts;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "password_changed_at", nullable = false)
    private Instant passwordChangedAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "auth_user_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "role", length = 32, nullable = false)
    private Set<SmartBillRole> roles = new LinkedHashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "auth_user_shops", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "shop_id", length = 64, nullable = false)
    private Set<String> shopIds = new LinkedHashSet<>();

    protected UserAccount() {
    }

    public UserAccount(String tenantId, String email, String phone, String fullName, String passwordHash,
                       Set<SmartBillRole> roles, Instant now) {
        this.tenantId = tenantId;
        this.email = email;
        this.phone = phone;
        this.fullName = fullName;
        this.passwordHash = passwordHash;
        this.status = UserStatus.ACTIVE;
        this.emailVerified = false;
        this.passwordChangedAt = now;
        this.roles.addAll(roles);
    }

    public boolean isLocked(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    public boolean isActive() {
        return status == UserStatus.ACTIVE;
    }

    /** Records a failed sign-in; locks the account once {@code maxAttempts} is reached. */
    public boolean recordFailedLogin(Instant now, int maxAttempts, java.time.Duration lockDuration) {
        if (lockedUntil != null && !lockedUntil.isAfter(now)) {
            failedLoginAttempts = 0;
            lockedUntil = null;
        }
        failedLoginAttempts++;
        if (failedLoginAttempts >= maxAttempts) {
            lockedUntil = now.plus(lockDuration);
            failedLoginAttempts = 0;
            return true;
        }
        return false;
    }

    public void recordSuccessfulLogin(Instant now) {
        failedLoginAttempts = 0;
        lockedUntil = null;
        lastLoginAt = now;
    }

    public void changePassword(String newHash, Instant now) {
        passwordHash = newHash;
        passwordChangedAt = now;
        failedLoginAttempts = 0;
        lockedUntil = null;
    }

    /** Transparent hash upgrade (e.g. raised BCrypt strength) after a successful login. */
    public void upgradePasswordHash(String newHash) {
        passwordHash = newHash;
    }

    /** Highest-privilege role, used as the single {@code role} the web client shows. */
    public Optional<SmartBillRole> primaryRole() {
        return roles.stream().min(Comparator.naturalOrder());
    }

    public String getTenantId() {
        return tenantId;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getFullName() {
        return fullName;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public UserStatus getStatus() {
        return status;
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    public int getFailedLoginAttempts() {
        return failedLoginAttempts;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }

    public Instant getPasswordChangedAt() {
        return passwordChangedAt;
    }

    public Set<SmartBillRole> getRoles() {
        return Set.copyOf(roles);
    }

    public Set<String> getShopIds() {
        return Set.copyOf(shopIds);
    }

    public void grantShop(String shopId) {
        shopIds.add(shopId);
    }

    public void disable() {
        status = UserStatus.DISABLED;
    }
}
