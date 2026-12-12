package com.smartbill.auth.service;

import com.smartbill.auth.config.AuthProperties;
import com.smartbill.auth.config.JwtKeyConfig.SigningKeys;
import com.smartbill.auth.crypto.SecureTokens;
import com.smartbill.auth.domain.RefreshToken;
import com.smartbill.auth.domain.RevocationReason;
import com.smartbill.auth.domain.UserAccount;
import com.smartbill.auth.repository.RefreshTokenRepository;
import com.smartbill.auth.repository.UserAccountRepository;
import com.smartbill.auth.web.dto.AuthSessionResponse;
import com.smartbill.auth.web.dto.UserProfileResponse;
import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.exception.UnauthorizedException;
import com.smartbill.common.security.JwtClaimNames;
import com.smartbill.common.security.RolePermissions;
import com.smartbill.common.security.SmartBillRole;
import com.smartbill.common.util.DateTimeUtils;
import com.smartbill.common.util.IdGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Issues RS256 access tokens and opaque refresh tokens, rotates refresh tokens and detects reuse.
 *
 * <p>Access tokens are short-lived (15 minutes by default) and stateless; refresh tokens are
 * single-use. Rotating a token revokes it and links it to its successor. If a revoked-by-rotation
 * token is presented again, someone else holds a copy, so the entire family is revoked and both
 * the attacker and the user must sign in again.
 */
@Service
public class TokenService {

    private static final Logger log = LoggerFactory.getLogger(TokenService.class);

    private final JwtEncoder jwtEncoder;
    private final SigningKeys signingKeys;
    private final AuthProperties properties;
    private final RefreshTokenRepository refreshTokens;
    private final UserAccountRepository users;

    public TokenService(JwtEncoder jwtEncoder, SigningKeys signingKeys, AuthProperties properties,
                        RefreshTokenRepository refreshTokens, UserAccountRepository users) {
        this.jwtEncoder = jwtEncoder;
        this.signingKeys = signingKeys;
        this.properties = properties;
        this.refreshTokens = refreshTokens;
        this.users = users;
    }

    /** Starts a new session (a new refresh-token family). Must run inside the caller's transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public AuthSessionResponse startSession(UserAccount user, boolean rememberMe, ClientInfo client) {
        Instant now = DateTimeUtils.nowUtc();
        Instant familyExpiresAt = now.plus(properties.getRefreshFamilyMaxLifetime());
        return issue(user, rememberMe, IdGenerator.newId(), familyExpiresAt, client, now);
    }

    /**
     * Exchanges a refresh token for a new access token and refresh token. Failures that revoke
     * tokens still commit those revocations before the 401 is returned.
     */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthSessionResponse refresh(String presentedToken, ClientInfo client) {
        Instant now = DateTimeUtils.nowUtc();
        RefreshToken current = refreshTokens.findForUpdateByTokenHash(SecureTokens.sha256(presentedToken))
                .orElseThrow(TokenService::invalidRefreshToken);
        if (current.isRevoked()) {
            if (current.getRevokeReason() == RevocationReason.ROTATED
                    || current.getRevokeReason() == RevocationReason.REUSE_DETECTED) {
                int revoked = refreshTokens.revokeFamily(current.getFamilyId(), RevocationReason.REUSE_DETECTED, now);
                log.warn("Refresh-token reuse detected for user {} (family {}, ip {}); revoked {} active token(s)",
                        current.getUserId(), current.getFamilyId(), client.ip(), revoked);
            }
            throw invalidRefreshToken();
        }
        if (current.isExpired(now)) {
            throw invalidRefreshToken();
        }
        UserAccount user = users.findById(current.getUserId()).orElseThrow(TokenService::invalidRefreshToken);
        if (!user.isActive()) {
            refreshTokens.revokeFamily(current.getFamilyId(), RevocationReason.ACCOUNT_DISABLED, now);
            throw new UnauthorizedException(ErrorCode.ACCOUNT_DISABLED, "This account has been deactivated");
        }
        AuthSessionResponse session = issue(user, current.isRememberMe(), current.getFamilyId(),
                current.getFamilyExpiresAt(), client, now);
        current.rotateTo(session.refreshTokenId(), now);
        return session;
    }

    /** Revokes the family of the given token. Unknown or already-revoked tokens are ignored (idempotent). */
    @Transactional
    public void logout(String presentedToken) {
        refreshTokens.findForUpdateByTokenHash(SecureTokens.sha256(presentedToken)).ifPresent(token ->
                refreshTokens.revokeFamily(token.getFamilyId(), RevocationReason.LOGOUT, DateTimeUtils.nowUtc()));
    }

    @Transactional
    public int revokeAll(UUID userId, RevocationReason reason) {
        return refreshTokens.revokeAllForUser(userId, reason, DateTimeUtils.nowUtc());
    }

    private AuthSessionResponse issue(UserAccount user, boolean rememberMe, UUID familyId, Instant familyExpiresAt,
                                      ClientInfo client, Instant now) {
        Instant accessExpiresAt = now.plus(properties.getAccessTokenTtl());
        String accessToken = encodeAccessToken(user, familyId, now, accessExpiresAt);

        String refreshValue = SecureTokens.newOpaqueToken();
        Instant refreshExpiresAt = now.plus(rememberMe ? properties.getRefreshTokenTtl()
                : properties.getSessionRefreshTokenTtl());
        if (refreshExpiresAt.isAfter(familyExpiresAt)) {
            refreshExpiresAt = familyExpiresAt;
        }
        if (!refreshExpiresAt.isAfter(now)) {
            throw invalidRefreshToken();
        }
        UUID refreshId = IdGenerator.newId();
        refreshTokens.save(new RefreshToken(refreshId, user.getId(), familyId, SecureTokens.sha256(refreshValue),
                rememberMe, now, refreshExpiresAt, familyExpiresAt, client.ip(), client.userAgent()));

        return new AuthSessionResponse(accessToken, "Bearer", accessExpiresAt.toEpochMilli(),
                properties.getAccessTokenTtl().toSeconds(), refreshValue, refreshExpiresAt.toEpochMilli(),
                UserProfileResponse.from(user), refreshId);
    }

    /** Claim naming the session (refresh-token family) a token belongs to, for {@code GET /auth/sessions}. */
    public static final String SESSION_ID_CLAIM = "sid";

    String encodeAccessToken(UserAccount user, UUID sessionId, Instant issuedAt, Instant expiresAt) {
        java.util.Set<String> permissions = new java.util.TreeSet<>(RolePermissions.forRoles(user.getRoles()));
        permissions.addAll(user.getExtraPermissions());
        List<String> roles = user.getRoles().stream().sorted().map(SmartBillRole::name).toList();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(properties.getIssuer())
                .subject(user.getId().toString())
                .audience(List.of(properties.getAudience()))
                .issuedAt(issuedAt)
                .notBefore(issuedAt)
                .expiresAt(expiresAt)
                .id(IdGenerator.newId().toString())
                .claim(JwtClaimNames.ROLES, roles)
                .claim(JwtClaimNames.PERMISSIONS, List.copyOf(permissions))
                .claim(SESSION_ID_CLAIM, sessionId.toString())
                .claim(JwtClaimNames.SHOP_IDS, user.getShopIds().stream().sorted().toList())
                .claim("email", user.getEmail())
                .claim("name", user.getFullName())
                .claim("token_use", "access");
        if (user.getTenantId() != null) {
            claims.claim(JwtClaimNames.TENANT_ID, user.getTenantId());
        }
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).keyId(signingKeys.activeKeyId()).type("JWT").build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }

    private static UnauthorizedException invalidRefreshToken() {
        return new UnauthorizedException(ErrorCode.INVALID_TOKEN, "Session expired. Please sign in again.");
    }
}
