package com.smartbill.product;

import com.smartbill.product.service.ProductCsvService;
import com.smartbill.product.service.ProductPricing;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class ProductUnitTests {

    @Test
    void taxableAndInclusivePricesRoundHalfUp() {
        assertThat(ProductPricing.taxableUnitPrice(new BigDecimal("118"), true, new BigDecimal("18"), BigDecimal.ZERO))
                .isEqualByComparingTo("100.00");
        assertThat(ProductPricing.taxableUnitPrice(new BigDecimal("100"), true, new BigDecimal("28"), new BigDecimal("12")))
                .isEqualByComparingTo("71.43");
        assertThat(ProductPricing.taxableUnitPrice(new BigDecimal("99.999"), false, new BigDecimal("5"), null))
                .hasToString("100.00");
        assertThat(ProductPricing.taxInclusivePrice(new BigDecimal("100"), false, new BigDecimal("18"), BigDecimal.ZERO))
                .isEqualByComparingTo("118.00");
    }

    @Test
    void gstRatesAreChecked() {
        assertThat(ProductPricing.isValidGstRate(new BigDecimal("18.00"))).isTrue();
        assertThat(ProductPricing.isValidGstRate(new BigDecimal("0.25"))).isTrue();
        assertThat(ProductPricing.isValidGstRate(new BigDecimal("13"))).isFalse();
        assertThat(ProductPricing.isValidGstRate(null)).isFalse();
    }

    @Test
    void csvCellsThatLookLikeFormulasAreNeutralised() {
        assertThat(ProductCsvService.safeForTest("=SUM(A1)")).isEqualTo("'=SUM(A1)");
        assertThat(ProductCsvService.safeForTest("+91 phone")).isEqualTo("'+91 phone");
        assertThat(ProductCsvService.safeForTest("Rice")).isEqualTo("Rice");
        assertThat(ProductCsvService.safeForTest(null)).isNull();
    }
}
