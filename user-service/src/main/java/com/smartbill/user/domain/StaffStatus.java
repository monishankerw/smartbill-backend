package com.smartbill.user.domain;

public enum StaffStatus {
    /** Invitation sent; the person has not set a password yet. */
    INVITED,
    ACTIVE,
    /** Deactivated: cannot sign in; all sessions revoked by the auth service. */
    DISABLED,
    /** The auth service refused to create the login (e.g. the e-mail belongs to another business). */
    INVITE_FAILED
}
