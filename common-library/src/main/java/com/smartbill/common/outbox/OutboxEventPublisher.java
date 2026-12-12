package com.smartbill.common.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbill.common.correlation.CorrelationIdUtils;
import com.smartbill.common.util.DateTimeUtils;
import com.smartbill.common.util.IdGenerator;
import jakarta.persistence.EntityManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.UUID;

/**
 * Records an integration event in the outbox table. It must be called inside the transaction that
 * makes the business change ({@link Propagation#MANDATORY}), so the event exists if and only if
 * the change was committed.
 */
public class OutboxEventPublisher {

    private final EntityManager entityManager;
    private final ObjectMapper objectMapper;

    public OutboxEventPublisher(EntityManager entityManager, ObjectMapper objectMapper) {
        this.entityManager = entityManager;
        this.objectMapper = objectMapper;
    }

    /**
     * @param topic         Kafka topic
     * @param aggregateType for example {@code user}
     * @param aggregateId   ID of the changed aggregate; also the Kafka key
     * @param eventType     for example {@code auth.user-registered}
     * @param version       payload schema version
     * @param tenantId      owning tenant, may be null for platform events
     * @param payload       event body, serialised as JSON
     * @return the envelope that will be sent
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public <T> EventEnvelope<T> publish(String topic, String aggregateType, String aggregateId, String eventType,
                                        int version, String tenantId, T payload) {
        Objects.requireNonNull(topic, "topic");
        Objects.requireNonNull(aggregateType, "aggregateType");
        Objects.requireNonNull(aggregateId, "aggregateId");
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(payload, "payload");
        UUID eventId = IdGenerator.newId();
        var now = DateTimeUtils.nowUtc();
        String correlationId = CorrelationIdUtils.currentOrNull();
        EventEnvelope<T> envelope = new EventEnvelope<>(eventId, eventType, version, tenantId, aggregateType,
                aggregateId, now, correlationId, payload);
        String json;
        try {
            json = objectMapper.writeValueAsString(envelope);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Event payload is not serialisable: " + eventType, e);
        }
        entityManager.persist(new OutboxEvent(eventId, aggregateType, aggregateId, eventType, topic, aggregateId,
                tenantId, correlationId, json, now));
        return envelope;
    }
}
