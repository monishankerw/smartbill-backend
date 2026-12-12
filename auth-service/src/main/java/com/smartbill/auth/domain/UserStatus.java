package com.smartbill.auth.domain;

public enum UserStatus {
    /** Created from a staff invitation; becomes ACTIVE when the person sets a password. */
    INVITED,
    ACTIVE,
    /** Deactivated by an owner or administrator; cannot sign in or refresh. */
    DISABLED
}
