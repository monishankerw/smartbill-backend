package com.smartbill.common.util;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Objects;

/**
 * Time handling rules: everything is stored and exchanged as UTC {@link Instant}s; a shop's local
 * zone (Asia/Kolkata by default) is applied only when computing day boundaries or formatting.
 */
public final class DateTimeUtils {

    public static final ZoneId UTC = ZoneOffset.UTC;
    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final Clock UTC_CLOCK = Clock.systemUTC();

    private DateTimeUtils() {
    }

    public static Instant nowUtc() {
        return Instant.now(UTC_CLOCK);
    }

    /** Use with an injected {@link Clock} so time-dependent code stays testable. */
    public static Instant nowUtc(Clock clock) {
        return Instant.now(Objects.requireNonNull(clock, "clock"));
    }

    public static ZonedDateTime toZone(Instant instant, ZoneId zone) {
        return Objects.requireNonNull(instant, "instant").atZone(Objects.requireNonNull(zone, "zone"));
    }

    public static ZonedDateTime toIst(Instant instant) {
        return toZone(instant, IST);
    }

    /** The UTC instant at which {@code date} starts in {@code zone}. */
    public static Instant startOfDay(LocalDate date, ZoneId zone) {
        return Objects.requireNonNull(date, "date").atStartOfDay(Objects.requireNonNull(zone, "zone")).toInstant();
    }

    /** The UTC instant at which the day after {@code date} starts in {@code zone} (exclusive bound). */
    public static Instant endOfDayExclusive(LocalDate date, ZoneId zone) {
        return startOfDay(Objects.requireNonNull(date, "date").plusDays(1), zone);
    }

    /** ISO-8601 in UTC, e.g. {@code 2026-04-01T04:30:00Z}. */
    public static String formatIso(Instant instant) {
        return DateTimeFormatter.ISO_INSTANT.format(Objects.requireNonNull(instant, "instant"));
    }

    /** Parses an ISO-8601 instant, with {@code Z} or an explicit offset such as {@code +05:30}. */
    public static Instant parseIso(String text) {
        Objects.requireNonNull(text, "text");
        try {
            return OffsetDateTime.parse(text.trim()).toInstant();
        } catch (DateTimeParseException e) {
            return Instant.parse(text.trim());
        }
    }

    /** First day (1 April) of the Indian financial year that contains {@code date}. */
    public static LocalDate financialYearStart(LocalDate date) {
        Objects.requireNonNull(date, "date");
        int startYear = date.getMonthValue() >= 4 ? date.getYear() : date.getYear() - 1;
        return LocalDate.of(startYear, 4, 1);
    }

    /** Financial-year label such as {@code 2026-27}. */
    public static String financialYearLabel(LocalDate date) {
        int start = financialYearStart(date).getYear();
        return start + "-" + String.format("%02d", (start + 1) % 100);
    }
}
