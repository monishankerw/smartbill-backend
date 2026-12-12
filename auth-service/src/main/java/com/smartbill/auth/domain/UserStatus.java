package com.smartbill.auth.domain;

public enum UserStatus {
    ACTIVE,
    /** Deactivated by an owner or administrator; cannot sign in or refresh. */
    DISABLED
}
