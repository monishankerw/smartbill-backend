package com.smartbill.common.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.UUID;

/** Parses the envelope JSON written by {@link com.smartbill.common.outbox.OutboxEventPublisher}. */
public class IncomingEventReader {

    private final ObjectMapper objectMapper;

    public IncomingEventReader(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public IncomingEvent read(String json) {
        if (json == null || json.isBlank()) {
            throw new MalformedEventException("Empty message");
        }
        try {
            JsonNode root = objectMapper.readTree(json);
            UUID eventId = UUID.fromString(required(root, "eventId"));
            String eventType = required(root, "eventType");
            JsonNode payload = root.get("payload");
            if (payload == null || payload.isNull()) {
                throw new MalformedEventException("Event " + eventId + " has no payload");
            }
            return new IncomingEvent(eventId, eventType, root.path("version").asInt(1), text(root, "tenantId"),
                    text(root, "aggregateId"), root.hasNonNull("occurredAt") ? Instant.parse(root.get("occurredAt").asText()) : null,
                    text(root, "correlationId"), payload, objectMapper);
        } catch (MalformedEventException e) {
            throw e;
        } catch (Exception e) {
            throw new MalformedEventException("Not a SmartBill event envelope: " + e.getMessage(), e);
        }
    }

    private static String required(JsonNode root, String field) {
        String value = text(root, field);
        if (value == null) {
            throw new MalformedEventException("Envelope field '" + field + "' is missing");
        }
        return value;
    }

    private static String text(JsonNode root, String field) {
        JsonNode node = root.get(field);
        return node == null || node.isNull() || node.asText().isBlank() ? null : node.asText();
    }
}
