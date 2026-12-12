package com.smartbill.common.util;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class DateTimeUtilsTest {

    @Test
    void nowUtcUsesInjectedClock() {
        Instant fixed = Instant.parse("2026-04-01T00:00:00Z");
        assertThat(DateTimeUtils.nowUtc(Clock.fixed(fixed, ZoneOffset.UTC))).isEqualTo(fixed);
        assertThat(DateTimeUtils.nowUtc()).isCloseTo(Instant.now(), org.assertj.core.api.Assertions.within(5,
                java.time.temporal.ChronoUnit.SECONDS));
    }

    @Test
    void istDayBoundariesAreConvertedToUtc() {
        LocalDate day = LocalDate.of(2026, 4, 1);
        assertThat(DateTimeUtils.startOfDay(day, DateTimeUtils.IST)).isEqualTo(Instant.parse("2026-03-31T18:30:00Z"));
        assertThat(DateTimeUtils.endOfDayExclusive(day, DateTimeUtils.IST))
                .isEqualTo(Instant.parse("2026-04-01T18:30:00Z"));
    }

    @Test
    void toIstShiftsByFiveAndAHalfHours() {
        assertThat(DateTimeUtils.toIst(Instant.parse("2026-01-01T00:00:00Z")).toLocalTime())
                .hasToString("05:30");
    }

    @Test
    void isoFormattingAndParsingRoundTrip() {
        Instant instant = Instant.parse("2026-12-12T10:15:30Z");
        assertThat(DateTimeUtils.formatIso(instant)).isEqualTo("2026-12-12T10:15:30Z");
        assertThat(DateTimeUtils.parseIso("2026-12-12T15:45:30+05:30")).isEqualTo(instant);
        assertThat(DateTimeUtils.parseIso("2026-12-12T10:15:30Z")).isEqualTo(instant);
    }

    @Test
    void financialYearRunsAprilToMarch() {
        assertThat(DateTimeUtils.financialYearStart(LocalDate.of(2027, 3, 31))).isEqualTo(LocalDate.of(2026, 4, 1));
        assertThat(DateTimeUtils.financialYearStart(LocalDate.of(2026, 4, 1))).isEqualTo(LocalDate.of(2026, 4, 1));
        assertThat(DateTimeUtils.financialYearLabel(LocalDate.of(2026, 12, 12))).isEqualTo("2026-27");
        assertThat(DateTimeUtils.financialYearLabel(LocalDate.of(2100, 1, 1))).isEqualTo("2099-00");
    }
}
