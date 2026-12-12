package com.smartbill.common.util;

import com.smartbill.common.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MoneyUtilsTest {

    @Test
    void ofParsesStringsToTwoDecimals() {
        assertThat(MoneyUtils.of("10")).isEqualByComparingTo("10.00").hasToString("10.00");
        assertThat(MoneyUtils.of(" 99.999 ")).hasToString("100.00");
    }

    @Test
    void ofRejectsGarbage() {
        assertThatThrownBy(() -> MoneyUtils.of("12abc")).isInstanceOf(ValidationException.class);
    }

    @ParameterizedTest
    @CsvSource({"0.005, 0.01", "0.004, 0.00", "2.345, 2.35", "-2.345, -2.35"})
    void normalizeRoundsHalfUp(String input, String expected) {
        assertThat(MoneyUtils.normalize(new BigDecimal(input))).hasToString(expected);
    }

    @Test
    void addAndSubtractKeepScale() {
        assertThat(MoneyUtils.add(new BigDecimal("0.1"), new BigDecimal("0.2"))).hasToString("0.30");
        assertThat(MoneyUtils.subtract(new BigDecimal("5"), new BigDecimal("7.5"))).hasToString("-2.50");
    }

    @Test
    void multiplyRoundsOnlyOnce() {
        // 1.250 kg at 33.33 per kg = 41.6625 -> 41.66
        assertThat(MoneyUtils.multiply(new BigDecimal("33.33"), new BigDecimal("1.250"))).hasToString("41.66");
        assertThat(MoneyUtils.multiply(new BigDecimal("19.99"), 3)).hasToString("59.97");
    }

    @Test
    void divideUsesExplicitRoundingAndRejectsZero() {
        assertThat(MoneyUtils.divide(new BigDecimal("100"), new BigDecimal("3"))).hasToString("33.33");
        assertThatThrownBy(() -> MoneyUtils.divide(BigDecimal.ONE, BigDecimal.ZERO))
                .isInstanceOf(ArithmeticException.class);
    }

    @Test
    void percentageComputesTaxAmount() {
        assertThat(MoneyUtils.percentage(new BigDecimal("1000.00"), new BigDecimal("18"))).hasToString("180.00");
        assertThat(MoneyUtils.percentage(new BigDecimal("99.99"), new BigDecimal("2.5"))).hasToString("2.50");
    }

    @Test
    void sumAndPaiseConversions() {
        assertThat(MoneyUtils.sum(List.of(new BigDecimal("1.10"), new BigDecimal("2.205")))).hasToString("3.31");
        assertThat(MoneyUtils.sum(List.of())).hasToString("0.00");
        assertThat(MoneyUtils.ofPaise(12345)).hasToString("123.45");
        assertThat(MoneyUtils.toPaise(new BigDecimal("123.456"))).isEqualTo(12346L);
        assertThat(MoneyUtils.ofRupees(7)).hasToString("7.00");
    }

    @Test
    void roundToRupeeAndSignChecks() {
        assertThat(MoneyUtils.roundToRupee(new BigDecimal("10.50"))).hasToString("11.00");
        assertThat(MoneyUtils.roundToRupee(new BigDecimal("10.49"))).hasToString("10.00");
        assertThat(MoneyUtils.isZero(MoneyUtils.ZERO)).isTrue();
        assertThat(MoneyUtils.isPositive(new BigDecimal("0.01"))).isTrue();
        assertThat(MoneyUtils.isNegative(new BigDecimal("-0.01"))).isTrue();
    }

    @Test
    void requireNonNegativeValidates() {
        assertThat(MoneyUtils.requireNonNegative(new BigDecimal("1.5"), "price")).hasToString("1.50");
        assertThatThrownBy(() -> MoneyUtils.requireNonNegative(new BigDecimal("-1"), "price"))
                .isInstanceOf(ValidationException.class)
                .satisfies(e -> assertThat(((ValidationException) e).getFieldErrors()).extracting("field")
                        .containsExactly("price"));
        assertThatThrownBy(() -> MoneyUtils.requireNonNegative(null, "price"))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void nullArgumentsAreRejected() {
        assertThatThrownBy(() -> MoneyUtils.add(null, BigDecimal.ONE)).isInstanceOf(NullPointerException.class);
    }
}
