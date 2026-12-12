package com.smartbill.inventory.domain;

/** REQUESTED → IN_TRANSIT (dispatch) → RECEIVED; REQUESTED or IN_TRANSIT → CANCELLED. */
public enum TransferStatus {
    REQUESTED,
    IN_TRANSIT,
    RECEIVED,
    CANCELLED
}
