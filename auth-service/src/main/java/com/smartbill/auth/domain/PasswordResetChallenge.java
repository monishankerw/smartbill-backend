package com.smartbill.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * A forgot-password flow: an OTP (stored hashed, limited attempts) that, once verified, is
 * exchanged for a single-use reset token (also stored hashed) that authorises the new password.
 */
@Entity
@Table(name = "auth_password_reset_challenges")
public class PasswordResetChallenge {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", length = 36, nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "user_id", length = 36, nullable = false, updatable = false)
    private UUID userId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "otp_hash", length = 64, nullable = false, updatable = false)
    private String otpHash;

    @Column(name = "otp_expires_at", nullable = false, updatable = false)
    private Instant otpExpiresAt;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "reset_token_hash", length = 64, unique = true)
    private String resetTokenHash;

    @Column(name = "reset_token_expires_at")
    private Instant resetTokenExpiresAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "requested_ip", length = 45, updatable = false)
    private String requestedIp;

    protected PasswordResetChallenge() {
    }

    public PasswordResetChallenge(UUID id, UUID userId, String otpHash, Instant now, Instant otpExpiresAt,
                                  String requestedIp) {
        this.id = id;
        this.userId = userId;
        this.otpHash = otpHash;
        this.createdAt = now;
        this.otpExpiresAt = otpExpiresAt;
        this.requestedIp = requestedIp;
    }

    /** Still waiting for the OTP: not consumed, not verified, not expired, attempts left. */
    public boolean acceptsOtp(Instant now, int maxAttempts) {
        return consumedAt == null && verifiedAt == null && otpExpiresAt.isAfter(now) && attempts < maxAttempts;
    }

    public void recordFailedAttempt(int maxAttempts, Instant now) {
        attempts++;
        if (attempts >= maxAttempts) {
            consumedAt = now;
        }
    }

    public void markVerified(String resetTokenHash, Instant now, Instant resetTokenExpiresAt) {
        this.verifiedAt = now;
        this.resetTokenHash = resetTokenHash;
        this.resetTokenExpiresAt = resetTokenExpiresAt;
    }

    public boolean acceptsResetToken(Instant now) {
        return consumedAt == null && verifiedAt != null && resetTokenExpiresAt != null && resetTokenExpiresAt.isAfter(now);
    }

    public void consume(Instant now) {
        if (consumedAt == null) {
            consumedAt = now;
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getOtpHash() {
        return otpHash;
    }

    public int getAttempts() {
        return attempts;
    }

    public Instant getConsumedAt() {
        return consumedAt;
    }
}
