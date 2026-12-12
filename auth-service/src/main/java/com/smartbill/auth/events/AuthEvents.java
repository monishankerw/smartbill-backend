package com.smartbill.auth.events;

import java.time.Instant;

/**
 * Integration events published by the auth service through the transactional outbox.
 * Each is wrapped in {@link com.smartbill.common.outbox.EventEnvelope}; the Kafka key is the user ID.
 */
public final class AuthEvents {

    public static final String AGGREGATE_USER = "user";
    public static final String USER_REGISTERED = "auth.user-registered";
    public static final String PASSWORD_RESET_REQUESTED = "auth.password-reset-requested";
    public static final String PASSWORD_CHANGED = "auth.password-changed";
    public static final String INVITATION_ISSUED = "auth.invitation-issued";
    public static final String INVITATION_ACCEPTED = "auth.invitation-accepted";
    public static final String CREDENTIAL_REJECTED = "auth.credential-rejected";
    /** Consumed from the user service. */
    public static final String STAFF_INVITED = "user.staff-invited";
    public static final String ACCESS_CHANGED = "user.access-changed";

    private AuthEvents() {
    }

    /** A business owner signed up. The tenant service creates the tenant and primary shop from it. */
    public record UserRegistered(String userId, String tenantId, String name, String email, String phone,
                                 String businessName, String gstin, Instant registeredAt) {
    }

    /**
     * The notification service delivers {@code otp} to {@code email}. The OTP is sensitive: the topic
     * must be readable only by the notification service, and its retention kept short.
     */
    public record PasswordResetRequested(String userId, String tenantId, String name, String email, String otp,
                                         Instant expiresAt) {
    }

    /**
     * The notification service e-mails the set-password link containing {@code token}. Sensitive
     * like the reset OTP: restricted topic, short retention.
     */
    public record InvitationIssued(String userId, String tenantId, String name, String email, String token,
                                   Instant expiresAt) {
    }

    /** Tells the user service the invitee has signed up (staff status becomes ACTIVE). */
    public record InvitationAccepted(String userId, String tenantId, Instant acceptedAt) {
    }

    /** Tells the user service the login could not be created; {@code reason} is e.g. EMAIL_TAKEN. */
    public record CredentialRejected(String userId, String tenantId, String reason, Instant rejectedAt) {
    }

    /** Payload of {@code user.staff-invited} (version 1). */
    public record StaffInvited(String userId, String tenantId, String name, String email, String phone,
                               java.util.List<String> roles, java.util.List<String> shopIds, String invitedBy,
                               Instant invitedAt) {
    }

    /** Payload of {@code user.access-changed} (version 1). */
    public record AccessChanged(String userId, String tenantId, java.util.List<String> roles,
                                java.util.List<String> shopIds, boolean active, Instant changedAt) {
    }

    /** Lets the notification service tell the user their password changed. */
    public record PasswordChanged(String userId, String tenantId, String name, String email, String via,
                                  Instant changedAt) {
    }
}
