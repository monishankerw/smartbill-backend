package com.smartbill.common.util;

import com.smartbill.common.exception.ValidationException;

import java.util.Locale;
import java.util.regex.Pattern;

/** Canonical forms of e-mail addresses and Indian mobile numbers, shared by every service. */
public final class ContactFormats {

    private static final Pattern INDIAN_MOBILE = Pattern.compile("^(?:\\+?91|0)?([6-9]\\d{9})$");

    private ContactFormats() {
    }

    public static String email(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    /** Returns {@code +91XXXXXXXXXX}; accepts spaces, dashes, brackets, a leading 0, 91 or +91. Blank → null. */
    public static String indianMobile(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        var matcher = INDIAN_MOBILE.matcher(phone.replaceAll("[\\s()-]", ""));
        if (!matcher.matches()) {
            throw new ValidationException("phone", "Enter a valid 10-digit Indian mobile number");
        }
        return "+91" + matcher.group(1);
    }
}
