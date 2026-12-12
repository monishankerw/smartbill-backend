package com.smartbill.auth.service;

import com.smartbill.auth.config.AuthProperties;
import com.smartbill.auth.domain.RevocationReason;
import com.smartbill.auth.domain.UserAccount;
import com.smartbill.auth.events.AuthEvents;
import com.smartbill.auth.ratelimit.AuthRateLimiter;
import com.smartbill.auth.ratelimit.RateLimitRule;
import com.smartbill.auth.repository.UserAccountRepository;
import com.smartbill.auth.web.dto.AuthDtos;
import com.smartbill.auth.web.dto.AuthSessionResponse;
import com.smartbill.auth.web.dto.UserProfileResponse;
import com.smartbill.common.exception.DuplicateResourceException;
import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.exception.ForbiddenException;
import com.smartbill.common.exception.ResourceNotFoundException;
import com.smartbill.common.exception.SmartBillException;
import com.smartbill.common.exception.UnauthorizedException;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.common.outbox.OutboxEventPublisher;
import com.smartbill.common.security.SmartBillRole;
import com.smartbill.common.util.DateTimeUtils;
import com.smartbill.common.util.IdGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** Registration, login, profile and password change. */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserAccountRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final OutboxEventPublisher outbox;
    private final AuthRateLimiter rateLimiter;
    private final AuthProperties properties;
    /** Compared against when the e-mail is unknown, so both paths cost one hash check. */
    private final String dummyHash;

    public AuthService(UserAccountRepository users, PasswordEncoder passwordEncoder, TokenService tokenService,
                       OutboxEventPublisher outbox, AuthRateLimiter rateLimiter, AuthProperties properties) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.outbox = outbox;
        this.rateLimiter = rateLimiter;
        this.properties = properties;
        this.dummyHash = passwordEncoder.encode("smartbill-timing-equaliser-" + UUID.randomUUID());
    }

    /**
     * Signs up a business owner: creates the account with a new tenant ID and the SHOP_OWNER role,
     * records {@code auth.user-registered} for the tenant service, and starts a session.
     */
    @Transactional
    public AuthSessionResponse register(AuthDtos.RegisterRequest request, ClientInfo client) {
        rateLimiter.check(RateLimitRule.REGISTER_PER_IP, client.ip());
        String email = InputNormalizer.email(request.email());
        String phone = InputNormalizer.indianMobile(request.phone());
        String gstin = InputNormalizer.gstin(request.gstin());
        InputNormalizer.checkPassword(request.password(), email, "password");
        if (users.existsByEmail(email)) {
            throw new DuplicateResourceException("An account with this email already exists");
        }
        Instant now = DateTimeUtils.nowUtc();
        String tenantId = IdGenerator.newId().toString();
        UserAccount user = new UserAccount(tenantId, email, phone, request.name().trim(),
                passwordEncoder.encode(request.password()), Set.of(SmartBillRole.SHOP_OWNER), now);
        UUID userId = user.ensureId();
        // The primary shop's ID is chosen here so the owner's first token already grants it; the
        // tenant service creates the shop with this ID from the event below.
        String primaryShopId = IdGenerator.newId().toString();
        user.grantShop(primaryShopId);
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateResourceException("An account with this email already exists");
        }
        outbox.publish(properties.getTopics().getUserRegistered(), AuthEvents.AGGREGATE_USER, userId.toString(),
                AuthEvents.USER_REGISTERED, 1, tenantId,
                new AuthEvents.UserRegistered(userId.toString(), tenantId, user.getFullName(), email, phone,
                        request.businessName().trim(), gstin, primaryShopId, now));
        log.info("Registered user {} for new tenant {}", userId, tenantId);
        return tokenService.startSession(user, true, client);
    }

    /**
     * Verifies e-mail and password. Failed attempts are counted per account (lockout) and rate
     * limited per IP and per account; the counters commit even though a 401 is thrown.
     */
    @Transactional(noRollbackFor = SmartBillException.class)
    public AuthSessionResponse login(AuthDtos.LoginRequest request, ClientInfo client) {
        String email = InputNormalizer.email(request.email());
        rateLimiter.check(RateLimitRule.LOGIN_PER_IP, client.ip());
        rateLimiter.check(RateLimitRule.LOGIN_PER_ACCOUNT, email);
        Instant now = DateTimeUtils.nowUtc();

        UserAccount user = users.findByEmail(email).orElse(null);
        if (user == null) {
            passwordEncoder.matches(request.password(), dummyHash);
            throw invalidCredentials();
        }
        if (user.isLocked(now)) {
            throw new ForbiddenException(ErrorCode.ACCOUNT_LOCKED,
                    "Too many failed sign-ins. Try again after " + DateTimeUtils.formatIso(user.getLockedUntil()));
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            AuthProperties.Lockout lockout = properties.getLockout();
            boolean locked = user.recordFailedLogin(now, lockout.getMaxFailedAttempts(), lockout.getLockDuration());
            if (locked) {
                log.warn("Locked user {} after repeated failed sign-ins (ip {})", user.getId(), client.ip());
                throw new ForbiddenException(ErrorCode.ACCOUNT_LOCKED,
                        "Too many failed sign-ins. Try again after " + DateTimeUtils.formatIso(user.getLockedUntil()));
            }
            throw invalidCredentials();
        }
        if (!user.isActive()) {
            throw new ForbiddenException(ErrorCode.ACCOUNT_DISABLED, "This account has been deactivated");
        }
        if (passwordEncoder.upgradeEncoding(user.getPasswordHash())) {
            user.upgradePasswordHash(passwordEncoder.encode(request.password()));
        }
        user.recordSuccessfulLogin(now);
        return tokenService.startSession(user, request.rememberMe(), client);
    }

    @Transactional(readOnly = true)
    public UserProfileResponse profile(UUID userId) {
        return UserProfileResponse.from(requireUser(userId));
    }

    /** Changes the password of the signed-in user and signs out every other session. */
    @Transactional
    public void changePassword(UUID userId, AuthDtos.ChangePasswordRequest request) {
        UserAccount user = requireUser(userId);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ValidationException("currentPassword", "Current password is incorrect");
        }
        if (request.currentPassword().equals(request.newPassword())) {
            throw new ValidationException("newPassword", "New password must differ from the current one");
        }
        InputNormalizer.checkPassword(request.newPassword(), user.getEmail(), "newPassword");
        Instant now = DateTimeUtils.nowUtc();
        user.changePassword(passwordEncoder.encode(request.newPassword()), now);
        tokenService.revokeAll(userId, RevocationReason.PASSWORD_CHANGED);
        outbox.publish(properties.getTopics().getPasswordChanged(), AuthEvents.AGGREGATE_USER, userId.toString(),
                AuthEvents.PASSWORD_CHANGED, 1, user.getTenantId(),
                new AuthEvents.PasswordChanged(userId.toString(), user.getTenantId(), user.getFullName(),
                        user.getEmail(), "change-password", now));
    }

    @Transactional
    public int logoutEverywhere(UUID userId) {
        requireUser(userId);
        return tokenService.revokeAll(userId, RevocationReason.LOGOUT_ALL);
    }

    private UserAccount requireUser(UUID userId) {
        return users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User", userId));
    }

    private static UnauthorizedException invalidCredentials() {
        return new UnauthorizedException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password");
    }
}
