package com.smartbill.product.service;

import com.smartbill.common.util.MoneyUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/** GST rates and price arithmetic for catalogue prices (all with {@link MoneyUtils} rounding). */
public final class ProductPricing {

    /**
     * GST rates accepted on products: the current and legacy slabs, including special rates for
     * precious metals (0.25, 3), some services (1.5, 7.5), 6% composition and the 40% rate.
     */
    public static final List<BigDecimal> GST_RATES = List.of("0", "0.1", "0.25", "1", "1.5", "3", "5", "6", "7.5",
            "12", "18", "28", "40").stream().map(BigDecimal::new).toList();
    public static final BigDecimal MAX_CESS = new BigDecimal("400");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private ProductPricing() {
    }

    public static boolean isValidGstRate(BigDecimal rate) {
        return rate != null && GST_RATES.stream().anyMatch(r -> r.compareTo(rate) == 0);
    }

    /** Unit price before tax: removes GST and cess from a tax-inclusive price. */
    public static BigDecimal taxableUnitPrice(BigDecimal price, boolean includesTax, BigDecimal gstRate, BigDecimal cessRate) {
        Objects.requireNonNull(price, "price");
        if (!includesTax) {
            return MoneyUtils.normalize(price);
        }
        BigDecimal totalRate = HUNDRED.add(gstRate).add(cessRate == null ? BigDecimal.ZERO : cessRate);
        return price.multiply(HUNDRED).divide(totalRate, MoneyUtils.SCALE, RoundingMode.HALF_UP);
    }

    /** Price the customer pays, including GST and cess. */
    public static BigDecimal taxInclusivePrice(BigDecimal price, boolean includesTax, BigDecimal gstRate, BigDecimal cessRate) {
        if (includesTax) {
            return MoneyUtils.normalize(price);
        }
        BigDecimal totalRate = HUNDRED.add(gstRate).add(cessRate == null ? BigDecimal.ZERO : cessRate);
        return price.multiply(totalRate).divide(HUNDRED, MoneyUtils.SCALE, RoundingMode.HALF_UP);
    }
}
