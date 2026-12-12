package com.smartbill.common.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.UUID;

/** A received {@link com.smartbill.common.outbox.EventEnvelope} whose payload is not yet typed. */
public final class IncomingEvent {

    private final UUID eventId;
    private final String eventType;
    private final int version;
    private final String tenantId;
    private final String aggregateId;
    private final Instant occurredAt;
    private final String correlationId;
    private final JsonNode payload;
    private final ObjectMapper objectMapper;

    IncomingEvent(UUID eventId, String eventType, int version, String tenantId, String aggregateId, Instant occurredAt,
                  String correlationId, JsonNode payload, ObjectMapper objectMapper) {
        this.eventId = eventId;
        this.eventType = eventType;
        this.version = version;
        this.tenantId = tenantId;
        this.aggregateId = aggregateId;
        this.occurredAt = occurredAt;
        this.correlationId = correlationId;
        this.payload = payload;
        this.objectMapper = objectMapper;
    }

    /** Converts the payload; a payload that does not fit the type is malformed (no retry, dead-lettered). */
    public <T> T payload(Class<T> type) {
        try {
            return objectMapper.treeToValue(payload, type);
        } catch (Exception e) {
            throw new MalformedEventException("Payload of " + eventType + " is not a valid " + type.getSimpleName(), e);
        }
    }

    public UUID eventId() {
        return eventId;
    }

    public String eventType() {
        return eventType;
    }

    public int version() {
        return version;
    }

    public String tenantId() {
        return tenantId;
    }

    public String aggregateId() {
        return aggregateId;
    }

    public Instant occurredAt() {
        return occurredAt;
    }

    public String correlationId() {
        return correlationId;
    }
}
