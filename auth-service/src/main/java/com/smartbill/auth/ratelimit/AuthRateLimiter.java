package com.smartbill.auth.ratelimit;

import com.smartbill.auth.config.AuthProperties;
import com.smartbill.auth.crypto.SecureTokens;
import com.smartbill.common.exception.BusinessException;
import com.smartbill.common.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Throttles the unauthenticated auth endpoints. Keys are hashed so raw e-mail addresses never
 * reach Redis. If the store fails, the request is allowed or rejected per {@code fail-open};
 * the per-account lockout in the database still protects passwords either way.
 */
public class AuthRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(AuthRateLimiter.class);

    private final RateLimitStore store;
    private final AuthProperties.RateLimit config;

    public AuthRateLimiter(RateLimitStore store, AuthProperties.RateLimit config) {
        this.store = store;
        this.config = config;
    }

    public void check(RateLimitRule rule, String subject) {
        if (subject == null || subject.isBlank()) {
            return;
        }
        AuthProperties.Limit limit = rule.resolve(config);
        long count;
        try {
            count = store.increment(rule.key() + ":" + SecureTokens.sha256(subject), limit.getWindow());
        } catch (RuntimeException e) {
            log.warn("Rate-limit store unavailable for {}: {}", rule.key(), e.toString());
            if (config.isFailOpen()) {
                return;
            }
            throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE, "Please try again shortly");
        }
        if (count > limit.getRequests()) {
            throw new BusinessException(ErrorCode.RATE_LIMIT_EXCEEDED, "Too many attempts. Please try again later.");
        }
    }
}
