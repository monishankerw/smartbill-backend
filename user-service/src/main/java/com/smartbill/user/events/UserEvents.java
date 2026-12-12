package com.smartbill.user.events;

import java.time.Instant;
import java.util.List;

/** Events produced and consumed by the user service. */
public final class UserEvents {

    public static final String STAFF_INVITED = "user.staff-invited";
    public static final String ACCESS_CHANGED = "user.access-changed";

    /** Consumed. */
    public static final String AUTH_USER_REGISTERED = "auth.user-registered";
    public static final String AUTH_INVITATION_ACCEPTED = "auth.invitation-accepted";
    public static final String AUTH_CREDENTIAL_REJECTED = "auth.credential-rejected";
    public static final String TENANT_SHOP_CREATED = "tenant.shop-created";
    public static final String TENANT_SHOP_UPDATED = "tenant.shop-updated";

    private UserEvents() {
    }

    /** Ask the auth service to create a login and e-mail an invitation. */
    public record StaffInvited(String userId, String tenantId, String name, String email, String phone,
                               List<String> roles, List<String> shopIds, List<String> customPermissions,
                               String invitedBy, Instant invitedAt) {
    }

    /** The complete access of a user after a change; the auth service puts it into future tokens. */
    public record AccessChanged(String userId, String tenantId, List<String> roles, List<String> shopIds,
                                List<String> customPermissions, boolean active, Instant changedAt) {
    }

    public record UserRegistered(String userId, String tenantId, String name, String email, String phone,
                                 String businessName, String gstin, String primaryShopId, Instant registeredAt) {
    }

    public record ShopChanged(String shopId, String tenantId, String name, String code, String gstin, String state,
                              String stateCode, String city, boolean primary, boolean active, Instant changedAt) {
    }

    public record InvitationAccepted(String userId, String tenantId, Instant acceptedAt) {
    }

    public record CredentialRejected(String userId, String tenantId, String reason, Instant rejectedAt) {
    }
}
