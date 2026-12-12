package com.smartbill.inventory.domain;

/** Why stock changed. The sign of {@link StockMovement#getQuantityChange()} says which way. */
public enum MovementType {
    OPENING,
    STOCK_IN,
    PURCHASE,
    STOCK_OUT,
    SALE,
    ADJUSTMENT,
    DAMAGE,
    TRANSFER_OUT,
    TRANSFER_IN,
    TRANSFER_RETURN
}
