package com.smartbill.tenant.domain;

import com.smartbill.common.entity.BaseEntity;
import com.smartbill.common.util.IndianStates;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * A business (the tenant) and its legal/business profile. Its ID is the tenant ID that the auth
 * service assigned at registration, so it is the same value as the {@code tenant_id} claim.
 */
@Entity
@Table(name = "tenants")
public class Tenant extends BaseEntity {

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "owner_user_id", length = 36, nullable = false, updatable = false)
    private UUID ownerUserId;

    @Column(name = "business_name", length = 150, nullable = false)
    private String businessName;

    @Column(name = "legal_name", length = 150)
    private String legalName;

    @Column(name = "gstin", length = 15)
    private String gstin;

    @Column(name = "pan", length = 10)
    private String pan;

    @Column(name = "phone", length = 16)
    private String phone;

    @Column(name = "email", length = 254)
    private String email;

    @Column(name = "website", length = 255)
    private String website;

    @Column(name = "address", length = 500)
    private String address;

    @Column(name = "city", length = 100)
    private String city;

    @Column(name = "state", length = 100)
    private String state;

    @Column(name = "state_code", length = 2)
    private String stateCode;

    @Column(name = "pincode", length = 6)
    private String pincode;

    @Column(name = "logo_data_url", columnDefinition = "mediumtext")
    private String logoDataUrl;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", length = 16, nullable = false)
    private TenantStatus status;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "onboarding_status", length = 16, nullable = false)
    private OnboardingStatus onboardingStatus;

    @Column(name = "onboarding_completed_at")
    private Instant onboardingCompletedAt;

    protected Tenant() {
    }

    public Tenant(UUID tenantId, UUID ownerUserId, String businessName, String gstin, String phone, String email) {
        assignId(tenantId);
        this.ownerUserId = ownerUserId;
        this.businessName = businessName;
        this.gstin = gstin;
        this.phone = phone;
        this.email = email;
        this.status = TenantStatus.ACTIVE;
        this.onboardingStatus = OnboardingStatus.IN_PROGRESS;
        this.stateCode = IndianStates.codeFromGstin(gstin).orElse(null);
        this.state = IndianStates.nameForCode(stateCode).orElse(null);
    }

    /** Replaces the business profile; the GST state code comes from the GSTIN, else from the state name. */
    public void updateProfile(String businessName, String legalName, String gstin, String pan, String phone,
                              String email, String website, String address, String city, String state,
                              String pincode, String logoDataUrl) {
        this.businessName = businessName;
        this.legalName = legalName;
        this.gstin = gstin;
        this.pan = pan;
        this.phone = phone;
        this.email = email;
        this.website = website;
        this.address = address;
        this.city = city;
        this.state = state;
        this.pincode = pincode;
        this.logoDataUrl = logoDataUrl;
        this.stateCode = IndianStates.codeFromGstin(gstin).or(() -> IndianStates.codeForName(state)).orElse(null);
    }

    public boolean hasCompleteAddress() {
        return notBlank(address) && notBlank(city) && notBlank(state) && notBlank(pincode) && stateCode != null;
    }

    public void changeStatus(TenantStatus status) {
        this.status = status;
    }

    public void completeOnboarding(Instant now) {
        onboardingStatus = OnboardingStatus.COMPLETED;
        onboardingCompletedAt = now;
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    public UUID getOwnerUserId() {
        return ownerUserId;
    }

    public String getBusinessName() {
        return businessName;
    }

    public String getLegalName() {
        return legalName;
    }

    public String getGstin() {
        return gstin;
    }

    public String getPan() {
        return pan;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public String getWebsite() {
        return website;
    }

    public String getAddress() {
        return address;
    }

    public String getCity() {
        return city;
    }

    public String getState() {
        return state;
    }

    public String getStateCode() {
        return stateCode;
    }

    public String getPincode() {
        return pincode;
    }

    public String getLogoDataUrl() {
        return logoDataUrl;
    }

    public TenantStatus getStatus() {
        return status;
    }

    public OnboardingStatus getOnboardingStatus() {
        return onboardingStatus;
    }

    public Instant getOnboardingCompletedAt() {
        return onboardingCompletedAt;
    }
}
