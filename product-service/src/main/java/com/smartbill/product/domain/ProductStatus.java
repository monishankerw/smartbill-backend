package com.smartbill.product.domain;

public enum ProductStatus {
    /** Sellable and visible in POS search. */
    ACTIVE,
    /** Temporarily not sold (e.g. seasonal); still editable and listed for staff. */
    INACTIVE,
    /** Retired: hidden by default, kept for invoice history; SKU and barcode stay reserved. */
    ARCHIVED
}
