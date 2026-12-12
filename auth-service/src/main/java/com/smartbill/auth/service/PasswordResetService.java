package com.smartbill.auth.service;

import com.smartbill.auth.config.AuthProperties;
import com.smartbill.auth.crypto.SecureTokens;
import com.smartbill.auth.domain.PasswordResetChallenge;
import com.smartbill.auth.domain.RevocationReason;
import com.smartbill.auth.domain.UserAccount;
import com.smartbill.auth.events.AuthEvents;
import com.smartbill.auth.ratelimit.AuthRateLimiter;
import com.smartbill.auth.ratelimit.RateLimitRule;
import com.smartbill.auth.repository.PasswordResetChallengeRepository;
import com.smartbill.auth.repository.UserAccountRepository;
import com.smartbill.auth.web.dto.AuthDtos;
import com.smartbill.auth.web.dto.PasswordResetTokenResponse;
import com.smartbill.common.exception.SmartBillException;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.common.outbox.OutboxEventPublisher;
import com.smartbill.common.util.DateTimeUtils;
import com.smartbill.common.util.IdGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Forgot-password flow in three steps, matching the web client:
 * <ol>
 *   <li>{@code forgot-password}: always answers the same way (no account enumeration); for an
 *       existing account it creates an OTP challenge and asks the notification service to send it;</li>
 *   <li>{@code verify-otp}: checks the OTP (limited attempts) and returns a single-use reset token;</li>
 *   <li>{@code reset-password}: sets the new password with that token, then signs out all sessions.</li>
 * </ol>
 */
@Service
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final String INVALID_OTP = "Invalid or expired OTP";

    private final UserAccountRepository users;
    private final PasswordResetChallengeRepository challenges;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final OutboxEventPublisher outbox;
    private final AuthRateLimiter rateLimiter;
    private final AuthProperties properties;

    public PasswordResetService(UserAccountRepository users, PasswordResetChallengeRepository challenges,
                                PasswordEncoder passwordEncoder, TokenService tokenService,
                                OutboxEventPublisher outbox, AuthRateLimiter rateLimiter, AuthProperties properties) {
        this.users = users;
        this.challenges = challenges;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.outbox = outbox;
        this.rateLimiter = rateLimiter;
        this.properties = properties;
    }

    @Transactional
    public void requestReset(AuthDtos.ForgotPasswordRequest request, ClientInfo client) {
        String email = InputNormalizer.email(request.email());
        rateLimiter.check(RateLimitRule.FORGOT_PASSWORD_PER_IP, client.ip());
        rateLimiter.check(RateLimitRule.FORGOT_PASSWORD_PER_ACCOUNT, email);
        UserAccount user = users.findByEmail(email).orElse(null);
        if (user == null || !user.isActive()) {
            log.debug("Password reset requested for unknown or inactive e-mail");
            return;
        }
        Instant now = DateTimeUtils.nowUtc();
        challenges.findOpenForUpdate(user.getId()).forEach(open -> open.consume(now));

        AuthProperties.PasswordReset settings = properties.getPasswordReset();
        UUID challengeId = IdGenerator.newId();
        String otp = SecureTokens.newNumericCode(settings.getOtpLength());
        Instant expiresAt = now.plus(settings.getOtpTtl());
        challenges.save(new PasswordResetChallenge(challengeId, user.getId(), otpHash(challengeId, otp), now,
                expiresAt, client.ip()));
        outbox.publish(properties.getTopics().getPasswordResetRequested(), AuthEvents.AGGREGATE_USER,
                user.getId().toString(), AuthEvents.PASSWORD_RESET_REQUESTED, 1, user.getTenantId(),
                new AuthEvents.PasswordResetRequested(user.getId().toString(), user.getTenantId(), user.getFullName(),
                        user.getEmail(), otp, expiresAt));
    }

    /** Wrong codes count against the challenge; the attempt counter commits even though a 400 is thrown. */
    @Transactional(noRollbackFor = SmartBillException.class)
    public PasswordResetTokenResponse verifyOtp(AuthDtos.VerifyOtpRequest request, ClientInfo client) {
        rateLimiter.check(RateLimitRule.VERIFY_OTP_PER_IP, client.ip());
        UserAccount user = users.findByEmail(InputNormalizer.email(request.email()))
                .orElseThrow(() -> new ValidationException("otp", INVALID_OTP));
        Instant now = DateTimeUtils.nowUtc();
        int maxAttempts = properties.getPasswordReset().getMaxOtpAttempts();
        List<PasswordResetChallenge> open = challenges.findOpenForUpdate(user.getId());
        PasswordResetChallenge challenge = open.stream().findFirst()
                .filter(c -> c.acceptsOtp(now, maxAttempts))
                .orElseThrow(() -> new ValidationException("otp", INVALID_OTP));
        if (!SecureTokens.hashesEqual(challenge.getOtpHash(), otpHash(challenge.getId(), request.otp()))) {
            challenge.recordFailedAttempt(maxAttempts, now);
            throw new ValidationException("otp", INVALID_OTP);
        }
        String resetToken = SecureTokens.newOpaqueToken();
        Instant resetExpiresAt = now.plus(properties.getPasswordReset().getResetTokenTtl());
        challenge.markVerified(SecureTokens.sha256(resetToken), now, resetExpiresAt);
        return new PasswordResetTokenResponse(resetToken, resetExpiresAt.toEpochMilli());
    }

    @Transactional
    public void resetPassword(AuthDtos.ResetPasswordRequest request, ClientInfo client) {
        rateLimiter.check(RateLimitRule.RESET_PASSWORD_PER_IP, client.ip());
        Instant now = DateTimeUtils.nowUtc();
        PasswordResetChallenge challenge = challenges
                .findForUpdateByResetTokenHash(SecureTokens.sha256(request.resetToken()))
                .filter(c -> c.acceptsResetToken(now))
                .orElseThrow(() -> new ValidationException("resetToken", "Reset link expired. Start again."));
        UserAccount user = users.findById(challenge.getUserId())
                .filter(u -> u.getEmail().equals(InputNormalizer.email(request.email())))
                .orElseThrow(() -> new ValidationException("resetToken", "Reset link expired. Start again."));
        InputNormalizer.checkPassword(request.password(), user.getEmail(), "password");
        user.changePassword(passwordEncoder.encode(request.password()), now);
        challenge.consume(now);
        tokenService.revokeAll(user.getId(), RevocationReason.PASSWORD_CHANGED);
        outbox.publish(properties.getTopics().getPasswordChanged(), AuthEvents.AGGREGATE_USER, user.getId().toString(),
                AuthEvents.PASSWORD_CHANGED, 1, user.getTenantId(),
                new AuthEvents.PasswordChanged(user.getId().toString(), user.getTenantId(), user.getFullName(),
                        user.getEmail(), "reset-password", now));
        log.info("Password reset completed for user {} (ip {})", user.getId(), client.ip());
    }

    /** The challenge ID salts the hash, so equal OTPs in different challenges hash differently. */
    static String otpHash(UUID challengeId, String otp) {
        return SecureTokens.sha256(challengeId + ":" + otp);
    }
}
