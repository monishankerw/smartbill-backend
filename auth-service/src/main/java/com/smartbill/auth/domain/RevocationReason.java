package com.smartbill.auth.domain;

public enum RevocationReason {
    /** Exchanged for a newer token; presenting it again means it was stolen. */
    ROTATED,
    LOGOUT,
    LOGOUT_ALL,
    REUSE_DETECTED,
    PASSWORD_CHANGED,
    ACCOUNT_DISABLED
}
