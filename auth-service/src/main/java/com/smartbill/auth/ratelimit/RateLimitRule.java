package com.smartbill.auth.ratelimit;

import com.smartbill.auth.config.AuthProperties;

import java.time.Duration;

/** Named limits on the public auth endpoints, overridable via {@code smartbill.auth.rate-limit.limits.<name>}. */
public enum RateLimitRule {
    LOGIN_PER_IP("login-per-ip", 20, Duration.ofMinutes(1)),
    LOGIN_PER_ACCOUNT("login-per-account", 10, Duration.ofMinutes(15)),
    REGISTER_PER_IP("register-per-ip", 10, Duration.ofHours(1)),
    REFRESH_PER_IP("refresh-per-ip", 60, Duration.ofMinutes(1)),
    FORGOT_PASSWORD_PER_ACCOUNT("forgot-password-per-account", 3, Duration.ofMinutes(15)),
    FORGOT_PASSWORD_PER_IP("forgot-password-per-ip", 10, Duration.ofHours(1)),
    VERIFY_OTP_PER_IP("verify-otp-per-ip", 20, Duration.ofMinutes(15)),
    RESET_PASSWORD_PER_IP("reset-password-per-ip", 10, Duration.ofMinutes(15)),
    ACCEPT_INVITATION_PER_IP("accept-invitation-per-ip", 10, Duration.ofMinutes(15)),
    SEND_OTP_PER_ACCOUNT("send-otp-per-account", 5, Duration.ofHours(1));

    private final String key;
    private final int defaultRequests;
    private final Duration defaultWindow;

    RateLimitRule(String key, int defaultRequests, Duration defaultWindow) {
        this.key = key;
        this.defaultRequests = defaultRequests;
        this.defaultWindow = defaultWindow;
    }

    public String key() {
        return key;
    }

    public AuthProperties.Limit resolve(AuthProperties.RateLimit config) {
        AuthProperties.Limit configured = config.getLimits().get(key);
        int requests = configured != null && configured.getRequests() > 0 ? configured.getRequests() : defaultRequests;
        Duration window = configured != null && configured.getWindow() != null ? configured.getWindow() : defaultWindow;
        return new AuthProperties.Limit(requests, window);
    }
}
