package com.smartbill.common.util;

import com.smartbill.common.exception.ValidationException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.Objects;

/**
 * Money arithmetic in Indian rupees with explicit, consistent rounding.
 * Every result has {@link #SCALE} decimal places and uses {@link #ROUNDING}. There are deliberately
 * no {@code double} overloads: money enters as {@link BigDecimal}, a decimal string or paise.
 */
public final class MoneyUtils {

    /** Rupees are stored with two decimals (paise). */
    public static final int SCALE = 2;
    /** Half-up rounding, the convention used on Indian tax invoices. */
    public static final RoundingMode ROUNDING = RoundingMode.HALF_UP;
    /** Scale used for intermediate rates and ratios before the final rounding. */
    public static final int RATE_SCALE = 6;

    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(SCALE, ROUNDING);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private MoneyUtils() {
    }

    public static BigDecimal of(String amount) {
        Objects.requireNonNull(amount, "amount");
        try {
            return normalize(new BigDecimal(amount.trim()));
        } catch (NumberFormatException e) {
            throw new ValidationException("amount", "Invalid monetary amount: " + amount);
        }
    }

    public static BigDecimal ofRupees(long rupees) {
        return BigDecimal.valueOf(rupees).setScale(SCALE, ROUNDING);
    }

    public static BigDecimal ofPaise(long paise) {
        return BigDecimal.valueOf(paise, SCALE);
    }

    public static long toPaise(BigDecimal amount) {
        return normalize(amount).movePointRight(SCALE).longValueExact();
    }

    public static BigDecimal normalize(BigDecimal amount) {
        return Objects.requireNonNull(amount, "amount").setScale(SCALE, ROUNDING);
    }

    public static BigDecimal add(BigDecimal a, BigDecimal b) {
        return normalize(Objects.requireNonNull(a, "a").add(Objects.requireNonNull(b, "b")));
    }

    public static BigDecimal subtract(BigDecimal a, BigDecimal b) {
        return normalize(Objects.requireNonNull(a, "a").subtract(Objects.requireNonNull(b, "b")));
    }

    /** amount x factor (for example unit price x quantity of 1.250 kg), rounded once at the end. */
    public static BigDecimal multiply(BigDecimal amount, BigDecimal factor) {
        return normalize(Objects.requireNonNull(amount, "amount").multiply(Objects.requireNonNull(factor, "factor")));
    }

    public static BigDecimal multiply(BigDecimal amount, long quantity) {
        return multiply(amount, BigDecimal.valueOf(quantity));
    }

    public static BigDecimal divide(BigDecimal amount, BigDecimal divisor) {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(divisor, "divisor");
        if (divisor.signum() == 0) {
            throw new ArithmeticException("Division by zero");
        }
        return amount.divide(divisor, SCALE, ROUNDING);
    }

    /** ratePercent % of amount, e.g. percentage(1000.00, 18) = 180.00. */
    public static BigDecimal percentage(BigDecimal amount, BigDecimal ratePercent) {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(ratePercent, "ratePercent");
        return amount.multiply(ratePercent).divide(HUNDRED, SCALE, ROUNDING);
    }

    public static BigDecimal sum(Collection<BigDecimal> amounts) {
        Objects.requireNonNull(amounts, "amounts");
        return amounts.stream().map(a -> Objects.requireNonNull(a, "amount in collection"))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(SCALE, ROUNDING);
    }

    /** Rounds to whole rupees (half-up) while keeping two decimals, for "round off" lines. */
    public static BigDecimal roundToRupee(BigDecimal amount) {
        return Objects.requireNonNull(amount, "amount").setScale(0, ROUNDING).setScale(SCALE, ROUNDING);
    }

    public static boolean isZero(BigDecimal amount) {
        return Objects.requireNonNull(amount, "amount").signum() == 0;
    }

    public static boolean isPositive(BigDecimal amount) {
        return Objects.requireNonNull(amount, "amount").signum() > 0;
    }

    public static boolean isNegative(BigDecimal amount) {
        return Objects.requireNonNull(amount, "amount").signum() < 0;
    }

    public static BigDecimal requireNonNegative(BigDecimal amount, String field) {
        if (amount == null) {
            throw new ValidationException(field, field + " is required");
        }
        if (amount.signum() < 0) {
            throw new ValidationException(field, field + " must not be negative");
        }
        return normalize(amount);
    }
}
