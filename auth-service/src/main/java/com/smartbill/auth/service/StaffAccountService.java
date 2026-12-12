package com.smartbill.auth.service;

import com.smartbill.auth.config.AuthProperties;
import com.smartbill.auth.crypto.SecureTokens;
import com.smartbill.auth.domain.Invitation;
import com.smartbill.auth.domain.RevocationReason;
import com.smartbill.auth.domain.UserAccount;
import com.smartbill.auth.domain.UserStatus;
import com.smartbill.auth.events.AuthEvents;
import com.smartbill.auth.ratelimit.AuthRateLimiter;
import com.smartbill.auth.ratelimit.RateLimitRule;
import com.smartbill.auth.repository.InvitationRepository;
import com.smartbill.auth.repository.UserAccountRepository;
import com.smartbill.auth.web.dto.AuthSessionResponse;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.common.messaging.MalformedEventException;
import com.smartbill.common.outbox.OutboxEventPublisher;
import com.smartbill.common.security.SmartBillRole;
import com.smartbill.common.util.DateTimeUtils;
import com.smartbill.common.util.IdGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Staff logins driven by the user service: creates invited accounts, applies role and shop changes
 * to future tokens, and lets invitees choose their password.
 * <p>Defence in depth: events can never grant SUPER_ADMIN, never make someone SHOP_OWNER, never
 * change an owner's roles, and never touch a user of another tenant.
 */
@Service
public class StaffAccountService {

    private static final Logger log = LoggerFactory.getLogger(StaffAccountService.class);

    private final UserAccountRepository users;
    private final InvitationRepository invitations;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final OutboxEventPublisher outbox;
    private final AuthRateLimiter rateLimiter;
    private final AuthProperties properties;

    public StaffAccountService(UserAccountRepository users, InvitationRepository invitations,
                               PasswordEncoder passwordEncoder, TokenService tokenService, OutboxEventPublisher outbox,
                               AuthRateLimiter rateLimiter, AuthProperties properties) {
        this.users = users;
        this.invitations = invitations;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.outbox = outbox;
        this.rateLimiter = rateLimiter;
        this.properties = properties;
    }

    @Transactional
    public void onStaffInvited(AuthEvents.StaffInvited event) {
        UUID userId = uuid(event.userId());
        Set<SmartBillRole> roles = staffRoles(event.roles());
        Set<String> shops = new LinkedHashSet<>(event.shopIds() == null ? List.of() : event.shopIds());
        String email = InputNormalizer.email(event.email());
        Instant now = DateTimeUtils.nowUtc();

        UserAccount existing = users.findById(userId).orElse(null);
        if (existing != null) {
            requireSameTenant(existing, event.tenantId());
            if (existing.getStatus() == UserStatus.INVITED) {
                existing.replaceAccess(roles, shops);
                issueInvitation(existing, now);
            } else {
                log.info("Ignoring invitation for user {} who already has a login ({})", userId, existing.getStatus());
            }
            return;
        }
        if (users.existsByEmail(email)) {
            log.info("Rejecting invitation {}: e-mail already used by another account", userId);
            outbox.publish(properties.getTopics().getCredentials(), AuthEvents.AGGREGATE_USER, userId.toString(),
                    AuthEvents.CREDENTIAL_REJECTED, 1, event.tenantId(),
                    new AuthEvents.CredentialRejected(userId.toString(), event.tenantId(), "EMAIL_TAKEN", now));
            return;
        }
        UserAccount account = UserAccount.invited(userId, event.tenantId(), email, event.phone(), event.name(),
                passwordEncoder.encode(SecureTokens.newOpaqueToken()), roles, shops, now);
        users.saveAndFlush(account);
        issueInvitation(account, now);
    }

    @Transactional
    public void onAccessChanged(AuthEvents.AccessChanged event) {
        UUID userId = uuid(event.userId());
        UserAccount account = users.findById(userId).orElse(null);
        if (account == null) {
            log.info("Access change for unknown user {} ignored (login was never created)", userId);
            return;
        }
        requireSameTenant(account, event.tenantId());
        Set<SmartBillRole> requested = parseRoles(event.roles());
        Set<SmartBillRole> roles;
        if (account.getRoles().contains(SmartBillRole.SHOP_OWNER)) {
            if (!requested.equals(EnumSet.of(SmartBillRole.SHOP_OWNER))) {
                throw new MalformedEventException("An owner's roles cannot be changed by events");
            }
            roles = requested;
        } else {
            roles = staffRoles(event.roles());
        }
        account.replaceAccess(roles, new LinkedHashSet<>(event.shopIds() == null ? List.of() : event.shopIds()));
        boolean wasEnabled = account.getStatus() != UserStatus.DISABLED;
        account.setEnabled(event.active());
        if (wasEnabled && !event.active()) {
            users.saveAndFlush(account);
            int revoked = tokenService.revokeAll(userId, RevocationReason.ACCOUNT_DISABLED);
            log.info("Disabled user {}; revoked {} session(s)", userId, revoked);
        }
    }

    /** The invitee sets a password; returns a signed-in session. */
    @Transactional
    public AuthSessionResponse acceptInvitation(String token, String password, ClientInfo client) {
        rateLimiter.check(RateLimitRule.ACCEPT_INVITATION_PER_IP, client.ip());
        Instant now = DateTimeUtils.nowUtc();
        Invitation invitation = invitations.findForUpdateByTokenHash(SecureTokens.sha256(token))
                .filter(i -> i.isUsable(now))
                .orElseThrow(() -> new ValidationException("token", "This invitation link has expired or was already used"));
        UserAccount account = users.findById(invitation.getUserId())
                .filter(u -> u.getStatus() == UserStatus.INVITED)
                .orElseThrow(() -> new ValidationException("token", "This invitation link has expired or was already used"));
        InputNormalizer.checkPassword(password, account.getEmail(), "password");
        account.acceptInvitation(passwordEncoder.encode(password), now);
        invitation.accept(now);
        outbox.publish(properties.getTopics().getCredentials(), AuthEvents.AGGREGATE_USER, account.getId().toString(),
                AuthEvents.INVITATION_ACCEPTED, 1, account.getTenantId(),
                new AuthEvents.InvitationAccepted(account.getId().toString(), account.getTenantId(), now));
        return tokenService.startSession(account, false, client);
    }

    private void issueInvitation(UserAccount account, Instant now) {
        invitations.findOpenByUserId(account.getId()).forEach(open -> open.revoke(now));
        String token = SecureTokens.newOpaqueToken();
        Instant expiresAt = now.plus(properties.getInvitationTtl());
        invitations.save(new Invitation(IdGenerator.newId(), account.getId(), SecureTokens.sha256(token), now, expiresAt));
        outbox.publish(properties.getTopics().getInvitations(), AuthEvents.AGGREGATE_USER, account.getId().toString(),
                AuthEvents.INVITATION_ISSUED, 1, account.getTenantId(),
                new AuthEvents.InvitationIssued(account.getId().toString(), account.getTenantId(), account.getFullName(),
                        account.getEmail(), token, expiresAt));
    }

    /** Roles an event may grant to staff: never SUPER_ADMIN or SHOP_OWNER, and at least one. */
    private static Set<SmartBillRole> staffRoles(List<String> names) {
        Set<SmartBillRole> roles = parseRoles(names);
        if (roles.isEmpty() || roles.contains(SmartBillRole.SUPER_ADMIN) || roles.contains(SmartBillRole.SHOP_OWNER)) {
            throw new MalformedEventException("Staff events may only grant staff roles: " + names);
        }
        return roles;
    }

    private static Set<SmartBillRole> parseRoles(List<String> names) {
        Set<SmartBillRole> roles = EnumSet.noneOf(SmartBillRole.class);
        for (String name : names == null ? List.<String>of() : names) {
            roles.add(SmartBillRole.parse(name)
                    .orElseThrow(() -> new MalformedEventException("Unknown role " + name)));
        }
        return roles;
    }

    private static void requireSameTenant(UserAccount account, String tenantId) {
        if (account.getTenantId() == null || !account.getTenantId().equals(tenantId)) {
            throw new MalformedEventException("Event tenant does not match the account's tenant");
        }
    }

    private static UUID uuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (RuntimeException e) {
            throw new MalformedEventException("Invalid user ID " + value);
        }
    }
}
