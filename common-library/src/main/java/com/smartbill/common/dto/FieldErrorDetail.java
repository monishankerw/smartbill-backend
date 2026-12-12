package com.smartbill.common.dto;

/** One invalid input field and why it was rejected. */
public record FieldErrorDetail(String field, String message) {
}
