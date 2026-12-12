package com.smartbill.auth.web.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.UUID;

/**
 * Result of register, login and refresh. Matches the client's {@code AuthSession}
 * ({@code token, refreshToken, expiresAt, user}); times are epoch milliseconds (UTC).
 */
public record AuthSessionResponse(
        String token,
        String tokenType,
        long expiresAt,
        long expiresIn,
        String refreshToken,
        long refreshExpiresAt,
        UserProfileResponse user,
        @JsonIgnore UUID refreshTokenId) {
}
