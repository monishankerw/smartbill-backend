package com.smartbill.user.service;

import com.smartbill.common.dto.PaginatedResponse;
import com.smartbill.common.exception.BusinessException;
import com.smartbill.common.exception.DuplicateResourceException;
import com.smartbill.common.exception.ForbiddenException;
import com.smartbill.common.exception.ResourceNotFoundException;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.common.security.SmartBillRole;
import com.smartbill.common.tenant.TenantContext;
import com.smartbill.common.tenant.TenantPrincipal;
import com.smartbill.common.util.ContactFormats;
import com.smartbill.common.util.IdGenerator;
import com.smartbill.user.domain.KnownShop;
import com.smartbill.user.domain.StaffMember;
import com.smartbill.user.domain.StaffStatus;
import com.smartbill.user.repository.KnownShopRepository;
import com.smartbill.user.repository.StaffMemberRepository;
import com.smartbill.user.web.dto.StaffDtos;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Staff administration behind {@code /api/v1/users}. */
@Service
public class StaffService {

    private static final int MAX_PAGE_SIZE = 100;

    private final StaffMemberRepository staff;
    private final KnownShopRepository shops;
    private final RoleService roles;
    private final StaffEventPublisher events;

    public StaffService(StaffMemberRepository staff, KnownShopRepository shops, RoleService roles,
                        StaffEventPublisher events) {
        this.staff = staff;
        this.shops = shops;
        this.roles = roles;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PaginatedResponse<StaffDtos.StaffResponse> list(String q, SmartBillRole role, StaffStatus status,
                                                          int page, int size) {
        TenantPrincipal caller = TenantContext.require();
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by("fullName"));
        String pattern = q == null || q.isBlank() ? null : "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
        Page<StaffMember> result;
        if (StaffPolicy.isOwnerLevel(caller)) {
            result = staff.search(pattern, role, status, pageable);
        } else {
            Set<String> callerShops = caller.shopIds().isEmpty() ? Set.of("-") : caller.shopIds();
            result = staff.searchInShops(UUID.fromString(caller.userId()), callerShops, pattern, role, status, pageable);
        }
        List<StaffDtos.StaffResponse> items = result.getContent().stream().map(this::view).toList();
        return PaginatedResponse.of(items, result.getTotalElements(), result.getNumber(), result.getSize());
    }

    @Transactional(readOnly = true)
    public StaffDtos.StaffResponse get(UUID id) {
        return view(visible(id));
    }

    @Transactional(readOnly = true)
    public StaffDtos.StaffResponse me() {
        return view(self());
    }

    /** Invites a staff member; the auth service creates the login and sends the invitation link. */
    @Transactional
    public StaffDtos.StaffResponse invite(StaffDtos.CreateStaffRequest request) {
        TenantPrincipal caller = TenantContext.require();
        RoleService.ResolvedRoles resolved = roles.resolve(request.requestedRoles());
        Set<String> shopIds = request.requestedShops();
        if (resolved.isEmpty()) {
            throw new ValidationException("role", "Choose a role");
        }
        if (shopIds.isEmpty()) {
            throw new ValidationException("shopIds", "Assign at least one shop");
        }
        StaffPolicy.checkGrant(caller, resolved.system(), resolved.customPermissions(), shopIds);
        requireActiveShops(shopIds);
        String email = ContactFormats.email(request.email());
        if (staff.existsByEmail(email)) {
            throw new DuplicateResourceException("Staff member", "email", email);
        }
        StaffMember member = new StaffMember(IdGenerator.newId(), request.name().trim(), email,
                ContactFormats.indianMobile(request.phone()), StaffStatus.INVITED, resolved.system(), shopIds,
                caller.userId());
        member.replaceCustomRoles(resolved.customIds());
        try {
            staff.saveAndFlush(member);
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateResourceException("Staff member", "email", email);
        }
        events.invited(member, resolved.customPermissions(), caller.userId());
        return view(member);
    }

    /** {@code PUT /users/{id}}: own name/phone for anyone; roles and shops need {@code user:manage}. */
    @Transactional
    public StaffDtos.StaffResponse update(UUID id, StaffDtos.UpdateStaffRequest request) {
        TenantPrincipal caller = TenantContext.require();
        boolean self = id.toString().equals(caller.userId());
        if (!self && !canManage(caller)) {
            throw new ForbiddenException("You can only edit your own profile");
        }
        StaffMember member = self ? self() : visible(id);
        rename(member, request.name(), request.phone());
        if (request.requestedRoles() != null || request.requestedShops() != null) {
            applyAccess(caller, member, request.requestedRoles(), request.requestedShops());
        }
        return view(member);
    }

    @Transactional
    public StaffDtos.StaffResponse updateMe(StaffDtos.UpdateProfileRequest request) {
        StaffMember member = self();
        rename(member, request.name(), request.phone());
        return view(member);
    }

    @Transactional
    public StaffDtos.StaffResponse setStatus(UUID id, String status) {
        TenantPrincipal caller = TenantContext.require();
        requireManage(caller);
        StaffMember member = visible(id);
        StaffPolicy.checkManage(caller, member, roles.rolesOf(member).customPermissions());
        boolean active = "ACTIVE".equals(status);
        if (active && member.getStatus() == StaffStatus.DISABLED) {
            member.setStatus(StaffStatus.ACTIVE, null);
        } else if (!active && member.getStatus() != StaffStatus.DISABLED) {
            member.setStatus(StaffStatus.DISABLED, "Deactivated by " + caller.userId());
        }
        events.accessChanged(member, roles.rolesOf(member).customPermissions());
        return view(member);
    }

    @Transactional(readOnly = true)
    public StaffDtos.UserRolesResponse rolesOf(UUID id) {
        StaffMember member = visible(id);
        RoleService.ResolvedRoles resolved = roles.rolesOf(member);
        return new StaffDtos.UserRolesResponse(resolved.system().stream().sorted().map(Enum::name).toList(),
                customRefs(resolved), List.copyOf(roles.effectivePermissions(member)));
    }

    @Transactional
    public StaffDtos.UserRolesResponse assignRoles(UUID id, StaffDtos.AssignRolesRequest request) {
        TenantPrincipal caller = TenantContext.require();
        requireManage(caller);
        StaffMember member = visible(id);
        applyAccess(caller, member, Set.copyOf(request.roles()), null);
        return rolesOf(id);
    }

    @Transactional(readOnly = true)
    public StaffDtos.UserShopsResponse shopsOf(UUID id) {
        StaffMember member = visible(id);
        Map<String, KnownShop> known = shops.findAll().stream()
                .collect(Collectors.toMap(s -> s.getId().toString(), Function.identity()));
        List<String> ids = member.getShopIds().stream().sorted().toList();
        List<StaffDtos.ShopRef> refs = ids.stream().map(known::get).filter(java.util.Objects::nonNull)
                .map(s -> new StaffDtos.ShopRef(s.getId().toString(), s.getName(), s.getCode(), s.isPrimary(), s.isActive()))
                .toList();
        return new StaffDtos.UserShopsResponse(ids, refs);
    }

    @Transactional
    public StaffDtos.UserShopsResponse assignShops(UUID id, StaffDtos.AssignShopsRequest request) {
        TenantPrincipal caller = TenantContext.require();
        requireManage(caller);
        StaffMember member = visible(id);
        applyAccess(caller, member, null, Set.copyOf(request.shopIds()));
        return shopsOf(id);
    }

    @Transactional
    public StaffDtos.StaffResponse resendInvitation(UUID id) {
        TenantPrincipal caller = TenantContext.require();
        requireManage(caller);
        StaffMember member = visible(id);
        Set<String> customPermissions = roles.rolesOf(member).customPermissions();
        StaffPolicy.checkManage(caller, member, customPermissions);
        if (member.getStatus() != StaffStatus.INVITED && member.getStatus() != StaffStatus.INVITE_FAILED) {
            throw new BusinessException("This person has already accepted the invitation");
        }
        member.setStatus(StaffStatus.INVITED, null);
        events.invited(member, customPermissions, caller.userId());
        return view(member);
    }

    /**
     * {@code POST /internal/v1/users/access/validate}: fresh check of a user's access (tokens can be
     * up to 15 minutes old). Active staff only; owners may use any active shop of the tenant.
     */
    @Transactional(readOnly = true)
    public StaffDtos.AccessValidationResponse validateAccess(StaffDtos.AccessValidationRequest request) {
        UUID userId;
        try {
            userId = UUID.fromString(request.userId());
        } catch (IllegalArgumentException e) {
            throw new ValidationException("userId", "Not a user ID");
        }
        StaffMember member = staff.findById(userId).orElse(null);
        if (member == null) {
            return new StaffDtos.AccessValidationResponse(false, "USER_NOT_IN_TENANT", null, List.of(), List.of(), List.of());
        }
        Set<String> permissions = roles.effectivePermissions(member);
        List<String> shopIds = member.getShopIds().stream().sorted().toList();
        List<String> roleNames = member.getRoles().stream().sorted().map(Enum::name).toList();
        String reason = null;
        if (member.getStatus() != StaffStatus.ACTIVE) {
            reason = "USER_" + member.getStatus();
        } else if (request.shopId() != null && !request.shopId().isBlank()) {
            boolean shopActive = shops.findByActiveTrue().stream().anyMatch(s -> s.getId().toString().equals(request.shopId()));
            if (!shopActive || !(member.isOwner() || member.getShopIds().contains(request.shopId()))) {
                reason = "SHOP_ACCESS_DENIED";
            }
        }
        if (reason == null && request.permission() != null && !request.permission().isBlank()
                && !permissions.contains(request.permission())) {
            reason = "PERMISSION_DENIED";
        }
        return new StaffDtos.AccessValidationResponse(reason == null, reason, member.getStatus().name(), roleNames,
                List.copyOf(permissions), shopIds);
    }

    private void applyAccess(TenantPrincipal caller, StaffMember member, Set<String> roleIds, Set<String> shopIds) {
        StaffPolicy.checkManage(caller, member, roles.rolesOf(member).customPermissions());
        RoleService.ResolvedRoles resolved = roleIds != null ? roles.resolve(roleIds) : roles.rolesOf(member);
        Set<String> newShops = shopIds != null ? shopIds : member.getShopIds();
        if (resolved.isEmpty() || newShops.isEmpty()) {
            throw new ValidationException("A staff member needs at least one role and one shop");
        }
        StaffPolicy.checkGrant(caller, resolved.system(), resolved.customPermissions(), newShops);
        if (shopIds != null) {
            requireActiveShops(newShops);
        }
        member.replaceRoles(resolved.system());
        member.replaceCustomRoles(resolved.customIds());
        member.replaceShops(newShops);
        events.accessChanged(member, resolved.customPermissions());
    }

    private void rename(StaffMember member, String name, String phone) {
        if (name != null || phone != null) {
            member.rename(name != null ? name.trim() : member.getFullName(),
                    phone != null ? ContactFormats.indianMobile(phone) : member.getPhone());
        }
    }

    StaffDtos.StaffResponse view(StaffMember member) {
        RoleService.ResolvedRoles resolved = roles.rolesOf(member);
        List<String> shopIds = member.getShopIds().stream().sorted().toList();
        List<StaffDtos.RoleRef> custom = customRefs(resolved);
        String primary = member.primaryRole().map(Enum::name)
                .orElse(custom.isEmpty() ? null : custom.getFirst().name());
        return new StaffDtos.StaffResponse(member.getId().toString(), member.getFullName(), member.getEmail(),
                member.getPhone(), primary, member.getRoles().stream().sorted().map(Enum::name).toList(), custom,
                List.copyOf(roles.effectivePermissions(member)), shopIds.isEmpty() ? null : shopIds.getFirst(), shopIds,
                member.getStatus() == StaffStatus.ACTIVE, member.getStatus().name(), member.getStatusReason(),
                member.getCreatedAt(), member.getUpdatedAt());
    }

    private static List<StaffDtos.RoleRef> customRefs(RoleService.ResolvedRoles resolved) {
        return resolved.custom().stream()
                .map(r -> new StaffDtos.RoleRef(r.getId().toString(), r.getName(), RoleService.CUSTOM))
                .sorted(java.util.Comparator.comparing(StaffDtos.RoleRef::name)).toList();
    }

    private StaffMember self() {
        UUID self = UUID.fromString(TenantContext.require().userId());
        return staff.findById(self).orElseThrow(() -> new ResourceNotFoundException("Your staff profile is still being set up"));
    }

    private static boolean canManage(TenantPrincipal caller) {
        return caller.hasPermission("user:manage") || StaffPolicy.isOwnerLevel(caller);
    }

    private static void requireManage(TenantPrincipal caller) {
        if (!canManage(caller)) {
            throw new ForbiddenException("You cannot manage staff");
        }
    }

    /** Owners see everyone; others only themselves and people sharing a shop (else 404). */
    private StaffMember visible(UUID id) {
        TenantPrincipal caller = TenantContext.require();
        StaffMember member = staff.findById(id).orElseThrow(() -> new ResourceNotFoundException("Staff member", id));
        if (StaffPolicy.isOwnerLevel(caller) || id.toString().equals(caller.userId())) {
            return member;
        }
        if (member.getShopIds().stream().noneMatch(caller.shopIds()::contains)) {
            throw new ResourceNotFoundException("Staff member", id);
        }
        return member;
    }

    private void requireActiveShops(Set<String> shopIds) {
        Set<String> active = shops.findByActiveTrue().stream().map(s -> s.getId().toString()).collect(Collectors.toSet());
        for (String shopId : shopIds) {
            if (!active.contains(shopId)) {
                throw new ValidationException("shopIds", "Unknown or inactive shop: " + shopId);
            }
        }
    }
}
