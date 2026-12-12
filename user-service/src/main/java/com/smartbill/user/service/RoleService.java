package com.smartbill.user.service;

import com.smartbill.common.exception.BusinessException;
import com.smartbill.common.exception.DuplicateResourceException;
import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.exception.ResourceNotFoundException;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.common.security.RolePermissions;
import com.smartbill.common.security.SmartBillRole;
import com.smartbill.common.tenant.TenantContext;
import com.smartbill.common.tenant.TenantPrincipal;
import com.smartbill.user.domain.CustomRole;
import com.smartbill.user.domain.StaffMember;
import com.smartbill.user.repository.CustomRoleRepository;
import com.smartbill.user.repository.StaffMemberRepository;
import com.smartbill.user.web.dto.StaffDtos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Role catalogue: the fixed system roles (ID = name, read-only) and the tenant's custom roles
 * (ID = UUID). Only owners create or change custom roles, and only with tenant permissions.
 */
@Service
public class RoleService {

    public static final String SYSTEM = "SYSTEM";
    public static final String CUSTOM = "CUSTOM";

    private static final Map<String, String> DESCRIPTIONS = new LinkedHashMap<>();

    static {
        DESCRIPTIONS.put("shop:manage", "Edit shop details");
        DESCRIPTIONS.put("user:manage", "Invite and manage staff");
        DESCRIPTIONS.put("settings:manage", "Change business, invoice and tax settings");
        DESCRIPTIONS.put("subscription:manage", "Manage the SmartBill subscription");
        DESCRIPTIONS.put("product:read", "View products");
        DESCRIPTIONS.put("product:write", "Create and edit products");
        DESCRIPTIONS.put("inventory:read", "View stock");
        DESCRIPTIONS.put("inventory:write", "Adjust, transfer and receive stock");
        DESCRIPTIONS.put("invoice:create", "Create invoices (POS)");
        DESCRIPTIONS.put("invoice:read", "View invoices");
        DESCRIPTIONS.put("invoice:cancel", "Cancel invoices and create returns");
        DESCRIPTIONS.put("payment:collect", "Collect payments");
        DESCRIPTIONS.put("payment:read", "View payments");
        DESCRIPTIONS.put("payment:refund", "Issue refunds");
        DESCRIPTIONS.put("customer:read", "View customers");
        DESCRIPTIONS.put("customer:write", "Create and edit customers");
        DESCRIPTIONS.put("supplier:read", "View suppliers");
        DESCRIPTIONS.put("supplier:write", "Create and edit suppliers");
        DESCRIPTIONS.put("purchase:read", "View purchases");
        DESCRIPTIONS.put("purchase:write", "Create purchases and receive goods");
        DESCRIPTIONS.put("expense:read", "View expenses");
        DESCRIPTIONS.put("expense:write", "Record and approve expenses");
        DESCRIPTIONS.put("report:read", "View reports and dashboards");
        DESCRIPTIONS.put("audit:read", "View audit logs");
    }

    /** System roles and custom roles referenced by a set of role IDs. */
    public record ResolvedRoles(Set<SmartBillRole> system, List<CustomRole> custom) {

        public boolean isEmpty() {
            return system.isEmpty() && custom.isEmpty();
        }

        public Set<UUID> customIds() {
            Set<UUID> ids = new java.util.LinkedHashSet<>();
            custom.forEach(role -> ids.add(role.getId()));
            return ids;
        }

        public Set<String> customPermissions() {
            Set<String> permissions = new TreeSet<>();
            custom.forEach(role -> permissions.addAll(role.getPermissions()));
            return permissions;
        }
    }

    private final CustomRoleRepository customRoles;
    private final StaffMemberRepository staff;
    private final StaffEventPublisher events;

    public RoleService(CustomRoleRepository customRoles, StaffMemberRepository staff, StaffEventPublisher events) {
        this.customRoles = customRoles;
        this.staff = staff;
        this.events = events;
    }

    /** Resolves role IDs (system names or custom UUIDs of this tenant); unknown IDs are a 400. */
    public ResolvedRoles resolve(Collection<String> roleIds) {
        Set<SmartBillRole> system = EnumSet.noneOf(SmartBillRole.class);
        List<CustomRole> custom = new ArrayList<>();
        for (String id : roleIds) {
            var systemRole = SmartBillRole.parse(id);
            if (systemRole.isPresent()) {
                system.add(systemRole.get());
                continue;
            }
            UUID uuid;
            try {
                uuid = UUID.fromString(id);
            } catch (IllegalArgumentException e) {
                throw new ValidationException("roles", "Unknown role: " + id);
            }
            custom.add(customRoles.findById(uuid).orElseThrow(() -> new ValidationException("roles", "Unknown role: " + id)));
        }
        return new ResolvedRoles(system, custom);
    }

    public ResolvedRoles rolesOf(StaffMember member) {
        List<CustomRole> custom = member.getCustomRoleIds().isEmpty() ? List.of()
                : customRoles.findAllById(member.getCustomRoleIds());
        return new ResolvedRoles(member.getRoles(), custom);
    }

    public Set<String> effectivePermissions(StaffMember member) {
        ResolvedRoles roles = rolesOf(member);
        Set<String> permissions = new TreeSet<>(RolePermissions.forRoles(roles.system()));
        permissions.addAll(roles.customPermissions());
        return permissions;
    }

    @Transactional(readOnly = true)
    public List<StaffDtos.RoleResponse> list() {
        TenantPrincipal caller = TenantContext.require();
        Set<SmartBillRole> assignable = StaffPolicy.assignableRoles(caller);
        List<StaffDtos.RoleResponse> roles = new ArrayList<>();
        Arrays.stream(SmartBillRole.values()).filter(role -> role != SmartBillRole.SUPER_ADMIN)
                .forEach(role -> roles.add(new StaffDtos.RoleResponse(role.name(), role.name(), SYSTEM, null,
                        List.copyOf(RolePermissions.forRole(role)), false, assignable.contains(role))));
        customRoles.findAll(org.springframework.data.domain.Sort.by("name")).forEach(role ->
                roles.add(customView(role, caller)));
        return roles;
    }

    @Transactional
    public StaffDtos.RoleResponse create(StaffDtos.RoleRequest request) {
        String name = request.name().trim();
        if (SmartBillRole.parse(name).isPresent() || customRoles.existsByNameIgnoreCase(name)) {
            throw new DuplicateResourceException("Role", "name", name);
        }
        CustomRole role = new CustomRole(name, blank(request.description()), validPermissions(request.permissions()));
        customRoles.save(role);
        return customView(role, TenantContext.require());
    }

    @Transactional
    public StaffDtos.RoleResponse update(String id, StaffDtos.RoleRequest request) {
        CustomRole role = editable(id);
        String name = request.name().trim();
        if (!name.equalsIgnoreCase(role.getName())
                && (SmartBillRole.parse(name).isPresent() || customRoles.existsByNameIgnoreCase(name))) {
            throw new DuplicateResourceException("Role", "name", name);
        }
        role.rename(name, blank(request.description()));
        if (request.permissions() != null) {
            changePermissions(role, validPermissions(request.permissions()));
        }
        return customView(role, TenantContext.require());
    }

    @Transactional
    public StaffDtos.RoleResponse updatePermissions(String id, StaffDtos.PermissionsRequest request) {
        CustomRole role = editable(id);
        changePermissions(role, validPermissions(request.permissions()));
        return customView(role, TenantContext.require());
    }

    /** Only roles nobody holds can be deleted (409 otherwise). */
    @Transactional
    public void delete(String id) {
        CustomRole role = editable(id);
        if (staff.isCustomRoleInUse(role.getId())) {
            throw new BusinessException(ErrorCode.CONFLICT, "This role is still assigned to staff");
        }
        customRoles.delete(role);
    }

    public List<StaffDtos.PermissionResponse> permissions() {
        return RolePermissions.ALL.stream().sorted()
                .map(code -> new StaffDtos.PermissionResponse(code, code.substring(0, code.indexOf(':')),
                        DESCRIPTIONS.getOrDefault(code, code)))
                .toList();
    }

    private void changePermissions(CustomRole role, Set<String> permissions) {
        if (permissions.equals(role.getPermissions())) {
            return;
        }
        role.replacePermissions(permissions);
        customRoles.saveAndFlush(role);
        for (StaffMember member : staff.findByCustomRole(role.getId())) {
            events.accessChanged(member, rolesOf(member).customPermissions());
        }
    }

    private CustomRole editable(String id) {
        if (SmartBillRole.parse(id).isPresent()) {
            throw new BusinessException("System roles cannot be changed; create a custom role instead");
        }
        UUID uuid;
        try {
            uuid = UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            throw new ResourceNotFoundException("Role", id);
        }
        return customRoles.findById(uuid).orElseThrow(() -> new ResourceNotFoundException("Role", id));
    }

    private static Set<String> validPermissions(List<String> requested) {
        Set<String> permissions = new TreeSet<>(requested == null ? List.of() : requested);
        for (String permission : permissions) {
            if (!RolePermissions.ALL.contains(permission)) {
                throw new ValidationException("permissions", "Unknown permission: " + permission);
            }
        }
        return permissions;
    }

    private static StaffDtos.RoleResponse customView(CustomRole role, TenantPrincipal caller) {
        boolean assignable = StaffPolicy.isOwnerLevel(caller)
                || (caller.hasPermission("user:manage") && caller.permissions().containsAll(role.getPermissions()));
        return new StaffDtos.RoleResponse(role.getId().toString(), role.getName(), CUSTOM, role.getDescription(),
                List.copyOf(new TreeSet<>(role.getPermissions())), true, assignable);
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
