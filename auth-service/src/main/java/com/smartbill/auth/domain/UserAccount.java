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

    /** False until an invited person chooses a password. */
    @Column(name = "password_set", nullable = false)
    private boolean passwordSet = true;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "auth_user_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "role", length = 32, nullable = false)
    private Set<SmartBillRole> roles = new LinkedHashSet<>();

    @Column(name = "mobile_verified", nullable = false)
    private boolean mobileVerified;

    /** Extra permissions granted through the tenant's custom roles (user service), on top of role defaults. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "auth_user_permissions", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "permission", length = 64, nullable = false)
    private Set<String> extraPermissions = new LinkedHashSet<>();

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

    /**
     * An invited staff member. The ID comes from the user service; the password hash is of a random
     * secret nobody knows, so the account cannot sign in until the invitation is accepted.
     */
    public static UserAccount invited(java.util.UUID userId, String tenantId, String email, String phone,
                                      String fullName, String unusablePasswordHash, Set<SmartBillRole> roles,
                                      Set<String> shopIds, Instant now) {
        UserAccount account = new UserAccount(tenantId, email, phone, fullName, unusablePasswordHash, roles, now);
        account.assignId(userId);
        account.status = UserStatus.INVITED;
        account.passwordSet = false;
        account.shopIds.addAll(shopIds);
        return account;
    }

    /** The invitee chose a password: the account becomes active and the e-mail is proven. */
    public void acceptInvitation(String passwordHash, Instant now) {
        this.passwordHash = passwordHash;
        this.passwordChangedAt = now;
        this.passwordSet = true;
        this.emailVerified = true;
        this.status = UserStatus.ACTIVE;
    }

    /** Replaces roles and shop access as decided by the user service. */
    public void replaceAccess(Set<SmartBillRole> newRoles, Set<String> newShopIds) {
        roles.clear();
        roles.addAll(newRoles);
        shopIds.clear();
        shopIds.addAll(newShopIds);
    }

    public void replaceExtraPermissions(Set<String> permissions) {
        extraPermissions.clear();
        extraPermissions.addAll(permissions);
    }

    public Set<String> getExtraPermissions() {
        return Set.copyOf(extraPermissions);
    }

    public void markEmailVerified() {
        emailVerified = true;
    }

    public void markMobileVerified() {
        mobileVerified = true;
    }

    public boolean isMobileVerified() {
        return mobileVerified;
    }

    /** Enables or disables sign-in; re-enabling an account whose invite is pending keeps it INVITED. */
    public void setEnabled(boolean enabled) {
        if (!enabled) {
            status = UserStatus.DISABLED;
        } else if (status == UserStatus.DISABLED) {
            status = passwordSet ? UserStatus.ACTIVE : UserStatus.INVITED;
        }
    }

    public boolean isPasswordSet() {
        return passwordSet;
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
