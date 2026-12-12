package com.smartbill.auth.web.dto;

/** Returned by verify-otp: a single-use token that authorises reset-password. */
public record PasswordResetTokenResponse(String resetToken, long expiresAt) {
}
