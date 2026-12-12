package com.smartbill.auth.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Request bodies of the auth API. Field names match the Angular client's requests. */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 20) String phone,
            @NotBlank @Size(max = 128) String password,
            @NotBlank @Size(max = 150) String businessName,
            @Size(max = 15) String gstin) {
    }

    public record LoginRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 128) String password,
            Boolean remember) {

        public boolean rememberMe() {
            return Boolean.TRUE.equals(remember);
        }
    }

    public record RefreshRequest(@NotBlank @Size(max = 128) String refreshToken) {
    }

    public record LogoutRequest(@NotBlank @Size(max = 128) String refreshToken) {
    }

    public record ForgotPasswordRequest(@NotBlank @Email @Size(max = 254) String email) {
    }

    public record VerifyOtpRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Pattern(regexp = "\\d{4,10}", message = "must be the numeric code you received") String otp) {
    }

    public record ResetPasswordRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 128) String resetToken,
            @NotBlank @Size(max = 128) String password) {
    }

    public record AcceptInvitationRequest(
            @NotBlank @Size(max = 128) String token,
            @NotBlank @Size(max = 128) String password) {
    }

    public record ChangePasswordRequest(
            @NotBlank @Size(max = 128) String currentPassword,
            @NotBlank @Size(max = 128) String newPassword) {
    }
}
