package com.smartbill.user.domain;

import com.smartbill.common.entity.TenantEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import java.util.Set;
import java.util.TreeSet;

/**
 * A tenant-defined role: a named set of tenant permissions (never platform permissions), assigned
 * to staff in addition to (or instead of) the fixed system roles.
 */
@Entity
@Table(name = "custom_roles")
public class CustomRole extends TenantEntity {

    @Column(name = "name", length = 50, nullable = false)
    private String name;

    @Column(name = "description", length = 255)
    private String description;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "custom_role_permissions", joinColumns = @JoinColumn(name = "role_id"))
    @Column(name = "permission", length = 64, nullable = false)
    private Set<String> permissions = new TreeSet<>();

    protected CustomRole() {
    }

    public CustomRole(String name, String description, Set<String> permissions) {
        this.name = name;
        this.description = description;
        this.permissions.addAll(permissions);
    }

    public void rename(String name, String description) {
        this.name = name;
        this.description = description;
    }

    public void replacePermissions(Set<String> newPermissions) {
        permissions.clear();
        permissions.addAll(newPermissions);
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public Set<String> getPermissions() {
        return Set.copyOf(permissions);
    }
}
