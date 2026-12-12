package com.smartbill.auth.service;

import com.smartbill.auth.repository.PasswordResetChallengeRepository;
import com.smartbill.auth.repository.RefreshTokenRepository;
import com.smartbill.common.util.DateTimeUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;

/**
 * Hourly clean-up of expired refresh tokens, reset challenges and client-credentials
 * authorizations. Rows are kept for a week after expiry for incident investigation.
 * Idempotent, so running it on several instances at once is harmless.
 */
@Component
public class AuthMaintenanceJob {

    private static final Logger log = LoggerFactory.getLogger(AuthMaintenanceJob.class);
    private static final Duration KEEP_AFTER_EXPIRY = Duration.ofDays(7);

    private final RefreshTokenRepository refreshTokens;
    private final PasswordResetChallengeRepository challenges;
    private final JdbcTemplate jdbc;

    public AuthMaintenanceJob(RefreshTokenRepository refreshTokens, PasswordResetChallengeRepository challenges,
                              JdbcTemplate jdbc) {
        this.refreshTokens = refreshTokens;
        this.challenges = challenges;
        this.jdbc = jdbc;
    }

    @Scheduled(initialDelayString = "PT5M", fixedDelayString = "${smartbill.auth.maintenance-interval:PT1H}")
    @Transactional
    public void purgeExpired() {
        Instant cutoff = DateTimeUtils.nowUtc().minus(KEEP_AFTER_EXPIRY);
        int tokens = refreshTokens.deleteExpiredBefore(cutoff);
        int resets = challenges.deleteCreatedBefore(cutoff);
        int authorizations = jdbc.update(
                "delete from oauth2_authorization where access_token_expires_at < ?", Timestamp.from(cutoff));
        if (tokens + resets + authorizations > 0) {
            log.info("Purged {} refresh tokens, {} reset challenges, {} client authorizations",
                    tokens, resets, authorizations);
        }
    }
}
