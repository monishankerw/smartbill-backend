package com.smartbill.auth.service;

import com.smartbill.common.exception.ValidationException;

import java.util.Locale;
import java.util.regex.Pattern;

/** Canonical forms for e-mail, Indian mobile numbers and GSTIN, plus the password policy. */
public final class InputNormalizer {

    private static final Pattern INDIAN_MOBILE = Pattern.compile("^(?:\\+?91|0)?([6-9]\\d{9})$");
    private static final Pattern GSTIN = Pattern.compile("^\\d{2}[A-Z]{5}\\d{4}[A-Z][1-9A-Z]Z[0-9A-Z]$");
    public static final int PASSWORD_MIN = 8;
    public static final int PASSWORD_MAX = 128;

    private InputNormalizer() {
    }

    public static String email(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    /** Returns {@code +91XXXXXXXXXX}; accepts spaces, dashes, a leading 0, 91 or +91. */
    public static String indianMobile(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String digits = phone.replaceAll("[\\s()-]", "");
        var matcher = INDIAN_MOBILE.matcher(digits);
        if (!matcher.matches()) {
            throw new ValidationException("phone", "Enter a valid 10-digit Indian mobile number");
        }
        return "+91" + matcher.group(1);
    }

    public static String gstin(String gstin) {
        if (gstin == null || gstin.isBlank()) {
            return null;
        }
        String value = gstin.trim().toUpperCase(Locale.ROOT);
        if (!GSTIN.matcher(value).matches()) {
            throw new ValidationException("gstin", "Enter a valid 15-character GSTIN");
        }
        return value;
    }

    /**
     * 8–128 characters with at least one letter and one digit, not containing the e-mail's local
     * part. Long passphrases are allowed; there are no composition rules beyond that (NIST 800-63B).
     */
    public static void checkPassword(String password, String email, String field) {
        if (password == null || password.length() < PASSWORD_MIN || password.length() > PASSWORD_MAX) {
            throw new ValidationException(field, "Password must be " + PASSWORD_MIN + " to " + PASSWORD_MAX + " characters");
        }
        if (password.chars().noneMatch(Character::isLetter) || password.chars().noneMatch(Character::isDigit)) {
            throw new ValidationException(field, "Password must contain at least one letter and one digit");
        }
        if (email != null) {
            String local = email.contains("@") ? email.substring(0, email.indexOf('@')) : email;
            if (local.length() >= 4 && password.toLowerCase(Locale.ROOT).contains(local.toLowerCase(Locale.ROOT))) {
                throw new ValidationException(field, "Password must not contain your e-mail name");
            }
        }
    }
}
