package com.smartbill.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/** A verification OTP for the signed-in user's e-mail or mobile number. Stored hashed, limited attempts. */
@Entity
@Table(name = "auth_otp_challenges")
public class OtpChallenge {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", length = 36, nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "user_id", length = 36, nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "purpose", length = 32, nullable = false, updatable = false)
    private OtpPurpose purpose;

    @Column(name = "destination", length = 254, nullable = false, updatable = false)
    private String destination;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "otp_hash", length = 64, nullable = false, updatable = false)
    private String otpHash;

    @Column(name = "otp_expires_at", nullable = false, updatable = false)
    private Instant otpExpiresAt;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected OtpChallenge() {
    }

    public OtpChallenge(UUID id, UUID userId, OtpPurpose purpose, String destination, String otpHash, Instant now,
                        Instant expiresAt) {
        this.id = id;
        this.userId = userId;
        this.purpose = purpose;
        this.destination = destination;
        this.otpHash = otpHash;
        this.createdAt = now;
        this.otpExpiresAt = expiresAt;
    }

    public boolean isOpen(Instant now, int maxAttempts) {
        return consumedAt == null && otpExpiresAt.isAfter(now) && attempts < maxAttempts;
    }

    public void recordFailedAttempt(int maxAttempts, Instant now) {
        attempts++;
        if (attempts >= maxAttempts) {
            consumedAt = now;
        }
    }

    public void markVerified(Instant now) {
        verifiedAt = now;
        consumedAt = now;
    }

    public void consume(Instant now) {
        if (consumedAt == null) {
            consumedAt = now;
        }
    }

    public UUID getId() {
        return id;
    }

    public OtpPurpose getPurpose() {
        return purpose;
    }

    public String getDestination() {
        return destination;
    }

    public String getOtpHash() {
        return otpHash;
    }
}
