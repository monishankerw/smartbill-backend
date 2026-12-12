package com.smartbill.common.exception;

/** The requested resource does not exist, or is not visible to the caller's tenant. */
public class ResourceNotFoundException extends SmartBillException {

    public ResourceNotFoundException(String message) {
        super(ErrorCode.RESOURCE_NOT_FOUND, message);
    }

    public ResourceNotFoundException(String resource, Object id) {
        super(ErrorCode.RESOURCE_NOT_FOUND, resource + " not found with id " + id);
    }
}
