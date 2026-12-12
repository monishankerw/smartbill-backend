package com.smartbill.auth.web;

import com.smartbill.auth.ratelimit.AuthRateLimiter;
import com.smartbill.auth.ratelimit.RateLimitRule;
import com.smartbill.auth.service.AuthService;
import com.smartbill.auth.service.ClientInfo;
import com.smartbill.auth.service.PasswordResetService;
import com.smartbill.auth.service.SessionService;
import com.smartbill.auth.service.StaffAccountService;
import com.smartbill.auth.service.VerificationService;
import com.smartbill.auth.service.TokenService;
import com.smartbill.auth.web.dto.AuthDtos;
import com.smartbill.auth.web.dto.AuthSessionResponse;
import com.smartbill.auth.web.dto.PasswordResetTokenResponse;
import com.smartbill.auth.web.dto.UserProfileResponse;
import com.smartbill.common.dto.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Public and self-service auth endpoints under {@code /api/v1/auth}. Every response is wrapped in
 * {@link ApiResponse}; responses carrying tokens are marked {@code Cache-Control: no-store}.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final TokenService tokenService;
    private final PasswordResetService passwordResetService;
    private final AuthRateLimiter rateLimiter;
    private final StaffAccountService staffAccounts;
    private final VerificationService verification;
    private final SessionService sessions;

    public AuthController(AuthService authService, TokenService tokenService, PasswordResetService passwordResetService,
                          AuthRateLimiter rateLimiter, StaffAccountService staffAccounts,
                          VerificationService verification, SessionService sessions) {
        this.staffAccounts = staffAccounts;
        this.verification = verification;
        this.sessions = sessions;
        this.authService = authService;
        this.tokenService = tokenService;
        this.passwordResetService = passwordResetService;
        this.rateLimiter = rateLimiter;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthSessionResponse>> register(@Valid @RequestBody AuthDtos.RegisterRequest request,
                                                                     HttpServletRequest http) {
        AuthSessionResponse session = authService.register(request, ClientInfo.from(http));
        return noStore(HttpStatus.CREATED, ApiResponse.success(session, "Account created"));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthSessionResponse>> login(@Valid @RequestBody AuthDtos.LoginRequest request,
                                                                  HttpServletRequest http) {
        return noStore(HttpStatus.OK, ApiResponse.success(authService.login(request, ClientInfo.from(http)), "Signed in"));
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthSessionResponse>> refresh(@Valid @RequestBody AuthDtos.RefreshRequest request,
                                                                    HttpServletRequest http) {
        ClientInfo client = ClientInfo.from(http);
        rateLimiter.check(RateLimitRule.REFRESH_PER_IP, client.ip());
        return noStore(HttpStatus.OK, ApiResponse.success(tokenService.refresh(request.refreshToken(), client), "Refreshed"));
    }

    /** Revokes the session that owns the refresh token. Idempotent; needs no access token. */
    @PostMapping("/logout")
    public ApiResponse<Void> logout(@Valid @RequestBody AuthDtos.LogoutRequest request) {
        tokenService.logout(request.refreshToken());
        return ApiResponse.success(null, "Signed out");
    }

    @PostMapping("/logout-all")
    public ApiResponse<Void> logoutAll(@AuthenticationPrincipal Jwt jwt) {
        int revoked = authService.logoutEverywhere(UUID.fromString(jwt.getSubject()));
        return ApiResponse.success(null, "Signed out of " + revoked + " session(s)");
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(@Valid @RequestBody AuthDtos.ForgotPasswordRequest request,
                                                            HttpServletRequest http) {
        passwordResetService.requestReset(request, ClientInfo.from(http));
        return ResponseEntity.accepted().body(ApiResponse.success(null,
                "If an account exists for this email, an OTP has been sent"));
    }

    @PostMapping("/verify-otp")
    public ResponseEntity<ApiResponse<PasswordResetTokenResponse>> verifyOtp(
            @Valid @RequestBody AuthDtos.VerifyOtpRequest request, HttpServletRequest http) {
        return noStore(HttpStatus.OK, ApiResponse.success(
                passwordResetService.verifyOtp(request, ClientInfo.from(http)), "OTP verified"));
    }

    @PostMapping("/reset-password")
    public ApiResponse<Void> resetPassword(@Valid @RequestBody AuthDtos.ResetPasswordRequest request,
                                           HttpServletRequest http) {
        passwordResetService.resetPassword(request, ClientInfo.from(http));
        return ApiResponse.success(null, "Password updated. Please sign in.");
    }

    /** An invited staff member chooses a password and is signed in. */
    @PostMapping("/accept-invitation")
    public ResponseEntity<ApiResponse<AuthSessionResponse>> acceptInvitation(
            @Valid @RequestBody AuthDtos.AcceptInvitationRequest request, HttpServletRequest http) {
        return noStore(HttpStatus.OK, ApiResponse.success(
                staffAccounts.acceptInvitation(request.token(), request.password(), ClientInfo.from(http)), "Welcome"));
    }

    @PostMapping("/change-password")
    public ApiResponse<Void> changePassword(@AuthenticationPrincipal Jwt jwt,
                                            @Valid @RequestBody AuthDtos.ChangePasswordRequest request) {
        authService.changePassword(UUID.fromString(jwt.getSubject()), request);
        return ApiResponse.success(null, "Password changed. Other sessions were signed out.");
    }

    /** Sends a verification OTP for the caller's own e-mail ({@code EMAIL_VERIFICATION}) or mobile. */
    @PostMapping("/send-otp")
    public ResponseEntity<ApiResponse<java.util.Map<String, Object>>> sendOtp(@AuthenticationPrincipal Jwt jwt,
                                                                            @Valid @RequestBody AuthDtos.SendOtpRequest request) {
        java.time.Instant expiresAt = verification.sendOtp(UUID.fromString(jwt.getSubject()), request.purpose());
        return ResponseEntity.accepted().body(ApiResponse.success(
                java.util.Map.of("purpose", request.purpose().name(), "expiresAt", expiresAt.toEpochMilli()), "OTP sent"));
    }

    @PostMapping("/verify-email")
    public ApiResponse<UserProfileResponse> verifyEmail(@AuthenticationPrincipal Jwt jwt,
                                                        @Valid @RequestBody AuthDtos.VerifyCodeRequest request) {
        UUID userId = UUID.fromString(jwt.getSubject());
        verification.verify(userId, com.smartbill.auth.domain.OtpPurpose.EMAIL_VERIFICATION, request.otp());
        return ApiResponse.success(authService.profile(userId), "E-mail verified");
    }

    @PostMapping("/verify-mobile")
    public ApiResponse<UserProfileResponse> verifyMobile(@AuthenticationPrincipal Jwt jwt,
                                                         @Valid @RequestBody AuthDtos.VerifyCodeRequest request) {
        UUID userId = UUID.fromString(jwt.getSubject());
        verification.verify(userId, com.smartbill.auth.domain.OtpPurpose.MOBILE_VERIFICATION, request.otp());
        return ApiResponse.success(authService.profile(userId), "Mobile number verified");
    }

    @GetMapping("/sessions")
    public ApiResponse<java.util.List<SessionService.SessionView>> sessions(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.success(sessions.list(UUID.fromString(jwt.getSubject()),
                jwt.getClaimAsString(TokenService.SESSION_ID_CLAIM)));
    }

    @org.springframework.web.bind.annotation.DeleteMapping("/sessions/{id}")
    public ApiResponse<Void> revokeSession(@AuthenticationPrincipal Jwt jwt,
                                           @org.springframework.web.bind.annotation.PathVariable UUID id) {
        sessions.revoke(UUID.fromString(jwt.getSubject()), id);
        return ApiResponse.success(null, "Session revoked");
    }

    @GetMapping("/me")
    public ApiResponse<UserProfileResponse> me(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.success(authService.profile(UUID.fromString(jwt.getSubject())));
    }

    private static <T> ResponseEntity<T> noStore(HttpStatus status, T body) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(body);
    }
}
