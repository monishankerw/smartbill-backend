package com.smartbill.common.exception;

/** A resource with the same unique key already exists (HTTP 409). */
public class DuplicateResourceException extends SmartBillException {

    public DuplicateResourceException(String message) {
        super(ErrorCode.DUPLICATE_RESOURCE, message);
    }

    public DuplicateResourceException(String resource, String field, Object value) {
        super(ErrorCode.DUPLICATE_RESOURCE, resource + " already exists with " + field + " " + value);
    }
}
