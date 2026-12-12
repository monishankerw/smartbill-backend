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

    /** Result of provisioning a staff login. */
    public enum ProvisionOutcome {
        /** New INVITED account and invitation link. */
        CREATED,
        /** Account was still INVITED: access updated and a fresh link issued (the old one revoked). */
        REISSUED,
        /** The person already has a login; nothing changed. */
        ALREADY_ACTIVE,
        /** The e-mail belongs to another account; nothing created. */
        EMAIL_TAKEN
    }

    /** Event path ({@code user.staff-invited}): an e-mail clash is reported back with {@code auth.credential-rejected}. */
    @Transactional
    public void onStaffInvited(AuthEvents.StaffInvited event) {
        ProvisionOutcome outcome = provision(event);
        if (outcome == ProvisionOutcome.EMAIL_TAKEN) {
            outbox.publish(properties.getTopics().getCredentials(), AuthEvents.AGGREGATE_USER, event.userId(),
                    AuthEvents.CREDENTIAL_REJECTED, 1, event.tenantId(),
                    new AuthEvents.CredentialRejected(event.userId(), event.tenantId(), "EMAIL_TAKEN",
                            DateTimeUtils.nowUtc()));
        }
    }

    /** Creates (or re-invites) the login of a staff member; shared by the event and the internal API. */
    @Transactional
    public ProvisionOutcome provision(AuthEvents.StaffInvited event) {
        UUID userId = uuid(event.userId());
        Set<String> permissions = customPermissions(event.customPermissions());
        Set<SmartBillRole> roles = staffRoles(event.roles(), !permissions.isEmpty());
        Set<String> shops = new LinkedHashSet<>(event.shopIds() == null ? List.of() : event.shopIds());
        String email = InputNormalizer.email(event.email());
        Instant now = DateTimeUtils.nowUtc();

        UserAccount existing = users.findById(userId).orElse(null);
        if (existing != null) {
            requireSameTenant(existing, event.tenantId());
            if (existing.getStatus() == UserStatus.INVITED) {
                existing.replaceAccess(roles, shops);
                existing.replaceExtraPermissions(permissions);
                issueInvitation(existing, now);
                return ProvisionOutcome.REISSUED;
            }
            log.info("Ignoring invitation for user {} who already has a login ({})", userId, existing.getStatus());
            return ProvisionOutcome.ALREADY_ACTIVE;
        }
        if (users.existsByEmail(email)) {
            log.info("Rejecting invitation {}: e-mail already used by another account", userId);
            return ProvisionOutcome.EMAIL_TAKEN;
        }
        UserAccount account = UserAccount.invited(userId, event.tenantId(), email, event.phone(), event.name(),
                passwordEncoder.encode(SecureTokens.newOpaqueToken()), roles, shops, now);
        account.replaceExtraPermissions(permissions);
        users.saveAndFlush(account);
        issueInvitation(account, now);
        return ProvisionOutcome.CREATED;
    }

    /** Internal API: ends every session of a user of the calling tenant. */
    @Transactional
    public int revokeSessions(UUID userId, String tenantId) {
        UserAccount account = users.findById(userId)
                .orElseThrow(() -> new com.smartbill.common.exception.ResourceNotFoundException("Account", userId));
        if (tenantId == null || !tenantId.equals(account.getTenantId())) {
            throw new com.smartbill.common.exception.ResourceNotFoundException("Account", userId);
        }
        return tokenService.revokeAll(userId, RevocationReason.ACCOUNT_DISABLED);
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
        Set<String> permissions = customPermissions(event.customPermissions());
        Set<SmartBillRole> roles;
        if (account.getRoles().contains(SmartBillRole.SHOP_OWNER)) {
            if (!requested.equals(EnumSet.of(SmartBillRole.SHOP_OWNER))) {
                throw new MalformedEventException("An owner's roles cannot be changed by events");
            }
            roles = requested;
            permissions = Set.of();
        } else {
            roles = staffRoles(event.roles(), !permissions.isEmpty());
        }
        account.replaceAccess(roles, new LinkedHashSet<>(event.shopIds() == null ? List.of() : event.shopIds()));
        account.replaceExtraPermissions(permissions);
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

    /**
     * Roles an event may grant to staff: never SUPER_ADMIN or SHOP_OWNER. A staff member needs at
     * least one system role unless a custom role gives them permissions.
     */
    private static Set<SmartBillRole> staffRoles(List<String> names, boolean hasCustomPermissions) {
        Set<SmartBillRole> roles = parseRoles(names);
        if ((roles.isEmpty() && !hasCustomPermissions) || roles.contains(SmartBillRole.SUPER_ADMIN)
                || roles.contains(SmartBillRole.SHOP_OWNER)) {
            throw new MalformedEventException("Staff events may only grant staff roles: " + names);
        }
        return roles;
    }

    /** Custom-role permissions must be tenant permissions; platform permissions can never be granted. */
    private static Set<String> customPermissions(List<String> names) {
        Set<String> permissions = new java.util.TreeSet<>(names == null ? List.of() : names);
        if (!com.smartbill.common.security.RolePermissions.ALL.containsAll(permissions)) {
            throw new MalformedEventException("Unknown or non-grantable permissions: " + permissions);
        }
        return permissions;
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
