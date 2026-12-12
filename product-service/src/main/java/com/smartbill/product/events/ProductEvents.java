package com.smartbill.product.events;

/** Event types on {@code smartbill.product.products} (payload: {@code ProductSnapshot}, key: product ID). */
public final class ProductEvents {

    public static final String PRODUCT_CREATED = "product.product-created";
    public static final String PRODUCT_UPDATED = "product.product-updated";
    /** Also emitted (after product-updated) when price, MRP, GST or cess changed. */
    public static final String PRICE_CHANGED = "product.price-changed";
    public static final String STATUS_CHANGED = "product.status-changed";
    /** Consumed. */
    public static final String TENANT_CREATED = "tenant.tenant-created";

    private ProductEvents() {
    }
}
