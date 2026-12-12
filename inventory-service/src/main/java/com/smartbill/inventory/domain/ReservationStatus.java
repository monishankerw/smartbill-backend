package com.smartbill.inventory.domain;

/** RESERVED → COMMITTED (sale) or RELEASED (cancelled / failed payment) or EXPIRED (timeout). */
public enum ReservationStatus {
    RESERVED,
    COMMITTED,
    RELEASED,
    EXPIRED
}
