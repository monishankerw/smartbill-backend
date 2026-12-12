package com.smartbill.user.service;

import com.smartbill.common.dto.PaginatedResponse;
import com.smartbill.common.exception.BusinessException;
import com.smartbill.common.exception.DuplicateResourceException;
import com.smartbill.common.exception.ForbiddenException;
import com.smartbill.common.exception.ResourceNotFoundException;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.common.security.RolePermissions;
import com.smartbill.common.security.SmartBillRole;
import com.smartbill.common.tenant.TenantContext;
import com.smartbill.common.tenant.TenantPrincipal;
import com.smartbill.common.util.ContactFormats;
import com.smartbill.common.util.IdGenerator;
import com.smartbill.common.web.PageResponses;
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

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Staff administration: invitations, role and shop assignment, activation, self-service profile. */
@Service
public class StaffService {

    private static final int MAX_PAGE_SIZE = 100;

    private final StaffMemberRepository staff;
    private final KnownShopRepository shops;
    private final StaffEventPublisher events;

    public StaffService(StaffMemberRepository staff, KnownShopRepository shops, StaffEventPublisher events) {
        this.staff = staff;
        this.shops = shops;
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
        return PageResponses.from(result, StaffDtos.StaffResponse::from);
    }

    @Transactional(readOnly = true)
    public StaffDtos.StaffResponse get(UUID id) {
        return StaffDtos.StaffResponse.from(visible(id));
    }

    @Transactional(readOnly = true)
    public StaffDtos.StaffResponse me() {
        UUID self = UUID.fromString(TenantContext.require().userId());
        return StaffDtos.StaffResponse.from(staff.findById(self)
                .orElseThrow(() -> new ResourceNotFoundException("Your staff profile is still being set up")));
    }

    /** Invites a staff member: the auth service creates their login and e-mails an invitation link. */
    @Transactional
    public StaffDtos.StaffResponse invite(StaffDtos.CreateStaffRequest request) {
        TenantPrincipal caller = TenantContext.require();
        Set<SmartBillRole> roles = request.requestedRoles();
        Set<String> shopIds = request.requestedShops();
        if (roles.isEmpty()) {
            throw new ValidationException("role", "Choose a role");
        }
        if (shopIds.isEmpty()) {
            throw new ValidationException("shopIds", "Assign at least one shop");
        }
        StaffPolicy.checkGrant(caller, roles, shopIds);
        requireActiveShops(shopIds);
        String email = ContactFormats.email(request.email());
        if (staff.existsByEmail(email)) {
            throw new DuplicateResourceException("Staff member", "email", email);
        }
        StaffMember member = new StaffMember(IdGenerator.newId(), request.name().trim(), email,
                ContactFormats.indianMobile(request.phone()), StaffStatus.INVITED, roles, shopIds, caller.userId());
        try {
            staff.saveAndFlush(member);
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateResourceException("Staff member", "email", email);
        }
        events.invited(member, caller.userId());
        return StaffDtos.StaffResponse.from(member);
    }

    @Transactional
    public StaffDtos.StaffResponse update(UUID id, StaffDtos.UpdateStaffRequest request) {
        TenantPrincipal caller = TenantContext.require();
        StaffMember member = staff.findById(id).orElseThrow(() -> new ResourceNotFoundException("Staff member", id));
        boolean self = id.toString().equals(caller.userId());
        boolean canManage = caller.hasPermission("user:manage") || StaffPolicy.isOwnerLevel(caller);
        if (!self && !canManage) {
            throw new ForbiddenException("You can only edit your own profile");
        }
        if (!self) {
            visible(id);
        }
        if (request.name() != null || request.phone() != null) {
            member.rename(request.name() != null ? request.name().trim() : member.getFullName(),
                    request.phone() != null ? ContactFormats.indianMobile(request.phone()) : member.getPhone());
        }
        if (request.changesAccess()) {
            StaffPolicy.checkManage(caller, member);
            Set<SmartBillRole> roles = request.requestedRoles() != null ? request.requestedRoles() : member.getRoles();
            Set<String> shopIds = request.requestedShops() != null ? request.requestedShops() : member.getShopIds();
            if (roles.isEmpty() || shopIds.isEmpty()) {
                throw new ValidationException("A staff member needs at least one role and one shop");
            }
            StaffPolicy.checkGrant(caller, roles, shopIds);
            if (request.requestedShops() != null) {
                requireActiveShops(shopIds);
            }
            member.replaceRoles(roles);
            member.replaceShops(shopIds);
            if (request.active() != null) {
                applyActive(member, request.active());
            }
            events.accessChanged(member);
        }
        return StaffDtos.StaffResponse.from(member);
    }

    @Transactional
    public StaffDtos.StaffResponse setActive(UUID id, boolean active) {
        TenantPrincipal caller = TenantContext.require();
        StaffMember member = visible(id);
        StaffPolicy.checkManage(caller, member);
        applyActive(member, active);
        events.accessChanged(member);
        return StaffDtos.StaffResponse.from(member);
    }

    @Transactional
    public StaffDtos.StaffResponse resendInvitation(UUID id) {
        TenantPrincipal caller = TenantContext.require();
        StaffMember member = visible(id);
        StaffPolicy.checkManage(caller, member);
        if (member.getStatus() != StaffStatus.INVITED && member.getStatus() != StaffStatus.INVITE_FAILED) {
            throw new BusinessException("This person has already accepted the invitation");
        }
        member.setStatus(StaffStatus.INVITED, null);
        events.invited(member, caller.userId());
        return StaffDtos.StaffResponse.from(member);
    }

    @Transactional(readOnly = true)
    public List<StaffDtos.RoleResponse> roles() {
        Set<SmartBillRole> assignable = StaffPolicy.assignableRoles(TenantContext.require());
        return Arrays.stream(SmartBillRole.values()).filter(role -> role != SmartBillRole.SUPER_ADMIN)
                .map(role -> new StaffDtos.RoleResponse(role.name(), List.copyOf(RolePermissions.forRole(role)),
                        assignable.contains(role)))
                .toList();
    }

    private void applyActive(StaffMember member, boolean active) {
        if (active && member.getStatus() == StaffStatus.DISABLED) {
            member.setStatus(StaffStatus.ACTIVE, null);
        } else if (!active && member.getStatus() != StaffStatus.DISABLED) {
            member.setStatus(StaffStatus.DISABLED, "Deactivated by " + TenantContext.require().userId());
        }
    }

    /** Loads a staff member the caller may see: owners see everyone, others only people in their shops. */
    private StaffMember visible(UUID id) {
        TenantPrincipal caller = TenantContext.require();
        StaffMember member = staff.findById(id).orElseThrow(() -> new ResourceNotFoundException("Staff member", id));
        if (StaffPolicy.isOwnerLevel(caller) || id.toString().equals(caller.userId())) {
            return member;
        }
        boolean sharesShop = member.getShopIds().stream().anyMatch(caller.shopIds()::contains);
        if (!sharesShop) {
            throw new ResourceNotFoundException("Staff member", id);
        }
        return member;
    }

    private void requireActiveShops(Set<String> shopIds) {
        Set<String> active = shops.findByActiveTrue().stream().map(s -> s.getId().toString())
                .collect(Collectors.toSet());
        for (String shopId : shopIds) {
            if (!active.contains(shopId)) {
                throw new ValidationException("shopIds", "Unknown or inactive shop: " + shopId);
            }
        }
    }

    /** Exposed for the consumers: active shops of the current tenant. */
    @Transactional(readOnly = true)
    public List<KnownShop> activeShops() {
        return shops.findByActiveTrue();
    }
}
