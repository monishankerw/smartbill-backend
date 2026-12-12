package com.smartbill.product.service;

import com.smartbill.common.exception.ValidationException;

import java.util.UUID;

/** Request-value helpers. */
final class Ids {

    private Ids() {
    }

    static UUID optional(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException e) {
            throw new ValidationException(field, "Not a valid ID");
        }
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
