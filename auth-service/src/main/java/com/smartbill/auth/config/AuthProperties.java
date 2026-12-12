package com.smartbill.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** {@code smartbill.auth.*}: token lifetimes, signing keys, lockout, password reset and rate limits. */
@ConfigurationProperties(prefix = "smartbill.auth")
public class AuthProperties {

    /** Must equal the gateway's JWT_ISSUER_URI and spring.security.oauth2.authorizationserver.issuer. */
    private String issuer = "http://localhost:8081";
    private String audience = "smartbill-api";
    private Duration accessTokenTtl = Duration.ofMinutes(15);
    /** Refresh-token lifetime when the user ticks "remember me". */
    private Duration refreshTokenTtl = Duration.ofDays(30);
    /** Refresh-token lifetime for ordinary sessions. */
    private Duration sessionRefreshTokenTtl = Duration.ofHours(12);
    /** A rotation chain (family) never outlives this, however often it is refreshed. */
    private Duration refreshFamilyMaxLifetime = Duration.ofDays(90);

    private final Jwt jwt = new Jwt();
    private final Lockout lockout = new Lockout();
    private final PasswordReset passwordReset = new PasswordReset();
    private final RateLimit rateLimit = new RateLimit();
    private final Topics topics = new Topics();
    /** How long a staff invitation link stays valid. */
    private Duration invitationTtl = Duration.ofDays(7);

    public Duration getInvitationTtl() {
        return invitationTtl;
    }

    public void setInvitationTtl(Duration invitationTtl) {
        this.invitationTtl = invitationTtl;
    }

    public String getIssuer() {
        return issuer;
    }

    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }

    public String getAudience() {
        return audience;
    }

    public void setAudience(String audience) {
        this.audience = audience;
    }

    public Duration getAccessTokenTtl() {
        return accessTokenTtl;
    }

    public void setAccessTokenTtl(Duration accessTokenTtl) {
        this.accessTokenTtl = accessTokenTtl;
    }

    public Duration getRefreshTokenTtl() {
        return refreshTokenTtl;
    }

    public void setRefreshTokenTtl(Duration refreshTokenTtl) {
        this.refreshTokenTtl = refreshTokenTtl;
    }

    public Duration getSessionRefreshTokenTtl() {
        return sessionRefreshTokenTtl;
    }

    public void setSessionRefreshTokenTtl(Duration sessionRefreshTokenTtl) {
        this.sessionRefreshTokenTtl = sessionRefreshTokenTtl;
    }

    public Duration getRefreshFamilyMaxLifetime() {
        return refreshFamilyMaxLifetime;
    }

    public void setRefreshFamilyMaxLifetime(Duration refreshFamilyMaxLifetime) {
        this.refreshFamilyMaxLifetime = refreshFamilyMaxLifetime;
    }

    public Jwt getJwt() {
        return jwt;
    }

    public Lockout getLockout() {
        return lockout;
    }

    public PasswordReset getPasswordReset() {
        return passwordReset;
    }

    public RateLimit getRateLimit() {
        return rateLimit;
    }

    public Topics getTopics() {
        return topics;
    }

    public static class Jwt {
        /** Active signing key; its private key signs every new token. */
        private final KeyLocation signingKey = new KeyLocation();
        /** Retired public keys still published in the JWKS until tokens signed with them expire. */
        private List<KeyLocation> previousPublicKeys = new ArrayList<>();
        /**
         * Generate an in-memory key pair when no signing key is configured. Local development only:
         * every restart invalidates all issued tokens.
         */
        private boolean generateDevKey = false;

        public KeyLocation getSigningKey() {
            return signingKey;
        }

        public List<KeyLocation> getPreviousPublicKeys() {
            return previousPublicKeys;
        }

        public void setPreviousPublicKeys(List<KeyLocation> previousPublicKeys) {
            this.previousPublicKeys = previousPublicKeys;
        }

        public boolean isGenerateDevKey() {
            return generateDevKey;
        }

        public void setGenerateDevKey(boolean generateDevKey) {
            this.generateDevKey = generateDevKey;
        }
    }

    public static class KeyLocation {
        /** Key ID ({@code kid}) published in the JWKS and set in token headers. */
        private String id;
        /** PKCS#8 PEM ("BEGIN PRIVATE KEY"), e.g. file:/run/secrets/jwt-private.pem. */
        private Resource privateKey;
        /** X.509 SubjectPublicKeyInfo PEM ("BEGIN PUBLIC KEY"). */
        private Resource publicKey;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public Resource getPrivateKey() {
            return privateKey;
        }

        public void setPrivateKey(Resource privateKey) {
            this.privateKey = privateKey;
        }

        public Resource getPublicKey() {
            return publicKey;
        }

        public void setPublicKey(Resource publicKey) {
            this.publicKey = publicKey;
        }
    }

    public static class Lockout {
        private int maxFailedAttempts = 5;
        private Duration lockDuration = Duration.ofMinutes(15);

        public int getMaxFailedAttempts() {
            return maxFailedAttempts;
        }

        public void setMaxFailedAttempts(int maxFailedAttempts) {
            this.maxFailedAttempts = maxFailedAttempts;
        }

        public Duration getLockDuration() {
            return lockDuration;
        }

        public void setLockDuration(Duration lockDuration) {
            this.lockDuration = lockDuration;
        }
    }

    public static class PasswordReset {
        private Duration otpTtl = Duration.ofMinutes(10);
        private int otpLength = 6;
        private int maxOtpAttempts = 5;
        private Duration resetTokenTtl = Duration.ofMinutes(10);

        public Duration getOtpTtl() {
            return otpTtl;
        }

        public void setOtpTtl(Duration otpTtl) {
            this.otpTtl = otpTtl;
        }

        public int getOtpLength() {
            return otpLength;
        }

        public void setOtpLength(int otpLength) {
            this.otpLength = otpLength;
        }

        public int getMaxOtpAttempts() {
            return maxOtpAttempts;
        }

        public void setMaxOtpAttempts(int maxOtpAttempts) {
            this.maxOtpAttempts = maxOtpAttempts;
        }

        public Duration getResetTokenTtl() {
            return resetTokenTtl;
        }

        public void setResetTokenTtl(Duration resetTokenTtl) {
            this.resetTokenTtl = resetTokenTtl;
        }
    }

    public static class RateLimit {
        /** {@code redis} (shared by all instances) or {@code memory} (single instance, tests). */
        private String store = "redis";
        /** When the store is unreachable: allow (true) or reject (false) the request. */
        private boolean failOpen = true;
        /** Limits by name; see {@code RateLimitRule}. */
        private Map<String, Limit> limits = new LinkedHashMap<>();

        public String getStore() {
            return store;
        }

        public void setStore(String store) {
            this.store = store;
        }

        public boolean isFailOpen() {
            return failOpen;
        }

        public void setFailOpen(boolean failOpen) {
            this.failOpen = failOpen;
        }

        public Map<String, Limit> getLimits() {
            return limits;
        }

        public void setLimits(Map<String, Limit> limits) {
            this.limits = limits;
        }
    }

    public static class Limit {
        private int requests;
        private Duration window;

        public Limit() {
        }

        public Limit(int requests, Duration window) {
            this.requests = requests;
            this.window = window;
        }

        public int getRequests() {
            return requests;
        }

        public void setRequests(int requests) {
            this.requests = requests;
        }

        public Duration getWindow() {
            return window;
        }

        public void setWindow(Duration window) {
            this.window = window;
        }
    }

    public static class Topics {
        private String userRegistered = "smartbill.auth.user-registered";
        private String passwordResetRequested = "smartbill.auth.password-reset-requested";
        private String passwordChanged = "smartbill.auth.password-changed";
        /** Invitation links for the notification service. */
        private String invitations = "smartbill.auth.invitations";
        /** Verification OTPs for the notification service. */
        private String otp = "smartbill.auth.otp";
        /** Invitation outcomes for the user service. */
        private String credentials = "smartbill.auth.credentials";
        /** Consumed: staff invitations and access changes from the user service. */
        private String staff = "smartbill.user.staff";
        private int partitions = 3;
        private short replicationFactor = 1;
        /** Create the topics at startup through KafkaAdmin (topics are never auto-created by the broker). */
        private boolean create = true;

        public String getUserRegistered() {
            return userRegistered;
        }

        public void setUserRegistered(String userRegistered) {
            this.userRegistered = userRegistered;
        }

        public String getPasswordResetRequested() {
            return passwordResetRequested;
        }

        public void setPasswordResetRequested(String passwordResetRequested) {
            this.passwordResetRequested = passwordResetRequested;
        }

        public String getPasswordChanged() {
            return passwordChanged;
        }

        public void setPasswordChanged(String passwordChanged) {
            this.passwordChanged = passwordChanged;
        }

        public String getInvitations() {
            return invitations;
        }

        public void setInvitations(String invitations) {
            this.invitations = invitations;
        }

        public String getOtp() {
            return otp;
        }

        public void setOtp(String otp) {
            this.otp = otp;
        }

        public String getCredentials() {
            return credentials;
        }

        public void setCredentials(String credentials) {
            this.credentials = credentials;
        }

        public String getStaff() {
            return staff;
        }

        public void setStaff(String staff) {
            this.staff = staff;
        }

        public int getPartitions() {
            return partitions;
        }

        public void setPartitions(int partitions) {
            this.partitions = partitions;
        }

        public short getReplicationFactor() {
            return replicationFactor;
        }

        public void setReplicationFactor(short replicationFactor) {
            this.replicationFactor = replicationFactor;
        }

        public boolean isCreate() {
            return create;
        }

        public void setCreate(boolean create) {
            this.create = create;
        }
    }
}
