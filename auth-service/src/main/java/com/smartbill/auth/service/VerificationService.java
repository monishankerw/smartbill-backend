package com.smartbill.auth.service;

import com.smartbill.auth.config.AuthProperties;
import com.smartbill.auth.crypto.SecureTokens;
import com.smartbill.auth.domain.OtpChallenge;
import com.smartbill.auth.domain.OtpPurpose;
import com.smartbill.auth.domain.UserAccount;
import com.smartbill.auth.events.AuthEvents;
import com.smartbill.auth.ratelimit.AuthRateLimiter;
import com.smartbill.auth.ratelimit.RateLimitRule;
import com.smartbill.auth.repository.OtpChallengeRepository;
import com.smartbill.auth.repository.UserAccountRepository;
import com.smartbill.common.exception.BusinessException;
import com.smartbill.common.exception.ResourceNotFoundException;
import com.smartbill.common.exception.SmartBillException;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.common.outbox.OutboxEventPublisher;
import com.smartbill.common.util.DateTimeUtils;
import com.smartbill.common.util.IdGenerator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * E-mail and mobile verification for the signed-in user: {@code send-otp} creates a hashed,
 * 10-minute, 5-attempt OTP (a new one invalidates the previous) and asks the notification service
 * to deliver it; {@code verify-email} / {@code verify-mobile} check it.
 */
@Service
public class VerificationService {

    private static final String INVALID_OTP = "Invalid or expired OTP";

    private final UserAccountRepository users;
    private final OtpChallengeRepository challenges;
    private final OutboxEventPublisher outbox;
    private final AuthRateLimiter rateLimiter;
    private final AuthProperties properties;

    public VerificationService(UserAccountRepository users, OtpChallengeRepository challenges, OutboxEventPublisher outbox,
                               AuthRateLimiter rateLimiter, AuthProperties properties) {
        this.users = users;
        this.challenges = challenges;
        this.outbox = outbox;
        this.rateLimiter = rateLimiter;
        this.properties = properties;
    }

    /** @return when the OTP expires */
    @Transactional
    public Instant sendOtp(UUID userId, OtpPurpose purpose) {
        UserAccount user = users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User", userId));
        rateLimiter.check(RateLimitRule.SEND_OTP_PER_ACCOUNT, userId + ":" + purpose);
        String destination;
        String channel;
        if (purpose == OtpPurpose.EMAIL_VERIFICATION) {
            if (user.isEmailVerified()) {
                throw new BusinessException("Your e-mail address is already verified");
            }
            destination = user.getEmail();
            channel = "EMAIL";
        } else {
            if (user.getPhone() == null) {
                throw new BusinessException("Add a mobile number to your profile first");
            }
            if (user.isMobileVerified()) {
                throw new BusinessException("Your mobile number is already verified");
            }
            destination = user.getPhone();
            channel = "SMS";
        }
        Instant now = DateTimeUtils.nowUtc();
        challenges.findOpenForUpdate(userId, purpose).forEach(open -> open.consume(now));
        UUID challengeId = IdGenerator.newId();
        String otp = SecureTokens.newNumericCode(properties.getPasswordReset().getOtpLength());
        Instant expiresAt = now.plus(properties.getPasswordReset().getOtpTtl());
        challenges.save(new OtpChallenge(challengeId, userId, purpose, destination,
                SecureTokens.sha256(challengeId + ":" + otp), now, expiresAt));
        outbox.publish(properties.getTopics().getOtp(), AuthEvents.AGGREGATE_USER, userId.toString(),
                AuthEvents.OTP_REQUESTED, 1, user.getTenantId(),
                new AuthEvents.OtpRequested(userId.toString(), user.getTenantId(), user.getFullName(), channel,
                        destination, purpose.name(), otp, expiresAt));
        return expiresAt;
    }

    /** Wrong codes count against the challenge even though a 400 is returned. */
    @Transactional(noRollbackFor = SmartBillException.class)
    public void verify(UUID userId, OtpPurpose purpose, String otp) {
        UserAccount user = users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User", userId));
        Instant now = DateTimeUtils.nowUtc();
        int maxAttempts = properties.getPasswordReset().getMaxOtpAttempts();
        OtpChallenge challenge = challenges.findOpenForUpdate(userId, purpose).stream().findFirst()
                .filter(c -> c.isOpen(now, maxAttempts))
                .orElseThrow(() -> new ValidationException("otp", INVALID_OTP));
        String currentDestination = purpose == OtpPurpose.EMAIL_VERIFICATION ? user.getEmail() : user.getPhone();
        if (!challenge.getDestination().equals(currentDestination)) {
            challenge.consume(now);
            throw new ValidationException("otp", INVALID_OTP);
        }
        if (!SecureTokens.hashesEqual(challenge.getOtpHash(), SecureTokens.sha256(challenge.getId() + ":" + otp))) {
            challenge.recordFailedAttempt(maxAttempts, now);
            throw new ValidationException("otp", INVALID_OTP);
        }
        challenge.markVerified(now);
        if (purpose == OtpPurpose.EMAIL_VERIFICATION) {
            user.markEmailVerified();
        } else {
            user.markMobileVerified();
        }
    }
}
