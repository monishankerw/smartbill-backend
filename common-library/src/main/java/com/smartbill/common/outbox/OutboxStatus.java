package com.smartbill.common.outbox;

public enum OutboxStatus {
    /** Waiting to be sent (or waiting for its next retry). */
    PENDING,
    /** Acknowledged by the broker. */
    PUBLISHED,
    /** Gave up after the maximum number of attempts; needs an operator. */
    FAILED
}
