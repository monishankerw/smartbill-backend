package com.smartbill.common.outbox;

import java.time.Instant;
import java.util.UUID;

/**
 * Wire format of every SmartBill integration event. Consumers deduplicate on {@code eventId} and
 * dispatch on {@code eventType} + {@code version}; the Kafka record key is the aggregate ID, so
 * events of one aggregate stay ordered within a partition.
 */
public record EventEnvelope<T>(
        UUID eventId,
        String eventType,
        int version,
        String tenantId,
        String aggregateType,
        String aggregateId,
        Instant occurredAt,
        String correlationId,
        T payload) {
}
