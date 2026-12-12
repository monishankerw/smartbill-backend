package com.smartbill.tenant.domain;

import com.smartbill.common.entity.TenantEntity;
import com.smartbill.common.util.IndianStates;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * A shop or branch of a tenant. Exactly one active shop is primary (the head office); a branch may
 * have its own GSTIN when it is registered in another state.
 */
@Entity
@Table(name = "shops")
public class Shop extends TenantEntity {

    @Column(name = "name", length = 150, nullable = false)
    private String name;

    @Column(name = "code", length = 20, nullable = false)
    private String code;

    @Column(name = "gstin", length = 15)
    private String gstin;

    @Column(name = "phone", length = 16)
    private String phone;

    @Column(name = "email", length = 254)
    private String email;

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

    @Column(name = "manager_name", length = 120)
    private String managerName;

    @Column(name = "is_primary", nullable = false)
    private boolean primary;

    @Column(name = "active", nullable = false)
    private boolean active;

    protected Shop() {
    }

    /** The primary shop created at registration uses the ID the auth service already put in the owner's token. */
    public Shop(java.util.UUID id, String name, String code, boolean primary) {
        this(name, code, primary);
        assignId(id);
    }

    public Shop(String name, String code, boolean primary) {
        this.name = name;
        this.code = code;
        this.primary = primary;
        this.active = true;
    }

    public void update(String name, String gstin, String phone, String email, String address, String city,
                       String state, String pincode, String managerName) {
        this.name = name;
        this.gstin = gstin;
        this.phone = phone;
        this.email = email;
        this.address = address;
        this.city = city;
        this.state = state;
        this.pincode = pincode;
        this.managerName = managerName;
        this.stateCode = IndianStates.codeFromGstin(gstin).or(() -> IndianStates.codeForName(state)).orElse(null);
    }

    public void setPrimary(boolean primary) {
        this.primary = primary;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public boolean hasCompleteAddress() {
        return address != null && !address.isBlank() && city != null && !city.isBlank() && stateCode != null
                && pincode != null && !pincode.isBlank();
    }

    public String getName() {
        return name;
    }

    public String getCode() {
        return code;
    }

    public String getGstin() {
        return gstin;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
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

    public String getManagerName() {
        return managerName;
    }

    public boolean isPrimary() {
        return primary;
    }

    public boolean isActive() {
        return active;
    }
}
