package com.smartbill.common.security;

/** Names of the custom claims the SmartBill authorization server puts in access tokens. */
public final class JwtClaimNames {

    /** Standard subject claim: the user's ID. */
    public static final String SUBJECT = "sub";
    public static final String TENANT_ID = "tenant_id";
    public static final String ROLES = "roles";
    public static final String PERMISSIONS = "permissions";
    public static final String SHOP_IDS = "shop_ids";

    /** Request header the client uses to pick the active shop; honoured only if the JWT allows it. */
    public static final String SHOP_HEADER = "X-Shop-Id";

    private JwtClaimNames() {
    }
}
