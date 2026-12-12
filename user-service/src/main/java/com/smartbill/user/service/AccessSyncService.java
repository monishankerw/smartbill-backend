package com.smartbill.user.service;

import com.smartbill.common.messaging.MalformedEventException;
import com.smartbill.common.security.SmartBillRole;
import com.smartbill.common.tenant.TenantContext;
import com.smartbill.common.util.ContactFormats;
import com.smartbill.user.domain.KnownShop;
import com.smartbill.user.domain.StaffMember;
import com.smartbill.user.domain.StaffStatus;
import com.smartbill.user.events.UserEvents;
import com.smartbill.user.repository.KnownShopRepository;
import com.smartbill.user.repository.StaffMemberRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Reacts to other services' events (always inside an idempotent consumer, with the event's tenant
 * as context):
 * <ul>
 *   <li>owner sign-up → owner staff record with every active shop;</li>
 *   <li>shop created/updated → shop read model; owners gain new shops; a deactivated shop is
 *       removed from everyone's access;</li>
 *   <li>invitation accepted / login rejected → staff status.</li>
 * </ul>
 * Every access change is published as {@code user.access-changed} for the auth service. Handlers
 * converge whatever order the events arrive in.
 */
@Service
public class AccessSyncService {

    private static final Logger log = LoggerFactory.getLogger(AccessSyncService.class);

    private final StaffMemberRepository staff;
    private final KnownShopRepository shops;
    private final StaffEventPublisher events;
    private final RoleService roles;

    public AccessSyncService(StaffMemberRepository staff, KnownShopRepository shops, StaffEventPublisher events,
                             RoleService roles) {
        this.staff = staff;
        this.shops = shops;
        this.events = events;
        this.roles = roles;
    }

    @Transactional
    public void onOwnerRegistered(UserEvents.UserRegistered event) {
        UUID ownerId = uuid(event.userId());
        requireTenant(event.tenantId());
        if (staff.existsById(ownerId)) {
            return;
        }
        Set<String> activeShops = shops.findByActiveTrue().stream().map(s -> s.getId().toString())
                .collect(Collectors.toCollection(java.util.LinkedHashSet::new));
        if (event.primaryShopId() != null) {
            // Already in the owner's token from registration; keep it even before the shop event arrives.
            activeShops.add(event.primaryShopId());
        }
        StaffMember owner = new StaffMember(ownerId, event.name(), ContactFormats.email(event.email()), event.phone(),
                StaffStatus.ACTIVE, Set.of(SmartBillRole.SHOP_OWNER), activeShops, null);
        staff.save(owner);
        if (!activeShops.isEmpty()) {
            events.accessChanged(owner, Set.of());
        }
        log.info("Created owner staff record {} for tenant {}", ownerId, event.tenantId());
    }

    @Transactional
    public void onShopChanged(UserEvents.ShopChanged event) {
        UUID shopId = uuid(event.shopId());
        requireTenant(event.tenantId());
        KnownShop shop = shops.findById(shopId).orElseGet(() -> new KnownShop(shopId));
        boolean wasActive = shop.getCode() != null && shop.isActive();
        shop.apply(event.name(), event.code(), event.primary(), event.active());
        shops.save(shop);

        if (event.active() && !wasActive) {
            for (StaffMember owner : staff.findByRole(SmartBillRole.SHOP_OWNER)) {
                if (owner.addShop(event.shopId())) {
                    events.accessChanged(owner, Set.of());
                }
            }
        } else if (!event.active() && wasActive) {
            for (StaffMember member : staff.findByShop(event.shopId())) {
                member.removeShop(event.shopId());
                events.accessChanged(member, roles.rolesOf(member).customPermissions());
            }
        }
    }

    @Transactional
    public void onInvitationAccepted(UserEvents.InvitationAccepted event) {
        requireTenant(event.tenantId());
        staff.findById(uuid(event.userId())).ifPresent(member -> {
            if (member.getStatus() == StaffStatus.INVITED || member.getStatus() == StaffStatus.INVITE_FAILED) {
                member.setStatus(StaffStatus.ACTIVE, null);
            }
        });
    }

    @Transactional
    public void onCredentialRejected(UserEvents.CredentialRejected event) {
        requireTenant(event.tenantId());
        staff.findById(uuid(event.userId())).ifPresent(member ->
                member.setStatus(StaffStatus.INVITE_FAILED, event.reason()));
    }

    private static void requireTenant(String tenantId) {
        if (tenantId == null || !tenantId.equals(TenantContext.requireTenantId())) {
            throw new MalformedEventException("Payload tenant does not match the envelope tenant");
        }
    }

    private static UUID uuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (RuntimeException e) {
            throw new MalformedEventException("Invalid ID in event: " + value);
        }
    }
}
