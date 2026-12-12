package com.smartbill.auth.domain;

/** What an OTP from {@code POST /auth/send-otp} proves. */
public enum OtpPurpose {
    EMAIL_VERIFICATION,
    MOBILE_VERIFICATION
}
