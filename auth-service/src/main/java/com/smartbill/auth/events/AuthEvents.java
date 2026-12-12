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

    /** Lets the notification service tell the user their password changed. */
    public record PasswordChanged(String userId, String tenantId, String name, String email, String via,
                                  Instant changedAt) {
    }
}
