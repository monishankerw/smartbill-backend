package com.smartbill.auth.service;

import com.smartbill.auth.domain.RefreshToken;
import com.smartbill.auth.domain.RevocationReason;
import com.smartbill.auth.repository.RefreshTokenRepository;
import com.smartbill.common.exception.ResourceNotFoundException;
import com.smartbill.common.util.DateTimeUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The signed-in user's active sessions. A session is a refresh-token family; its ID is the
 * {@code sid} claim of the access tokens issued in it.
 */
@Service
public class SessionService {

    public record SessionView(String id, Instant startedAt, Instant lastActiveAt, Instant expiresAt, String ipAddress,
                              String userAgent, boolean rememberMe, boolean current) {
    }

    private final RefreshTokenRepository refreshTokens;

    public SessionService(RefreshTokenRepository refreshTokens) {
        this.refreshTokens = refreshTokens;
    }

    @Transactional(readOnly = true)
    public List<SessionView> list(UUID userId, String currentSessionId) {
        Instant now = DateTimeUtils.nowUtc();
        return refreshTokens.findActiveByUserId(userId, now).stream()
                .map(token -> view(token, currentSessionId))
                .toList();
    }

    /** Revokes one of the caller's sessions; another user's session is reported as not found. */
    @Transactional
    public void revoke(UUID userId, UUID sessionId) {
        if (!refreshTokens.existsByFamilyIdAndUserId(sessionId, userId)) {
            throw new ResourceNotFoundException("Session", sessionId);
        }
        refreshTokens.revokeFamily(sessionId, RevocationReason.LOGOUT, DateTimeUtils.nowUtc());
    }

    private SessionView view(RefreshToken token, String currentSessionId) {
        String id = token.getFamilyId().toString();
        return new SessionView(id, refreshTokens.sessionStartedAt(token.getFamilyId()), token.getCreatedAt(),
                token.getExpiresAt(), token.getCreatedIp(), token.getUserAgent(), token.isRememberMe(),
                id.equals(currentSessionId));
    }
}
