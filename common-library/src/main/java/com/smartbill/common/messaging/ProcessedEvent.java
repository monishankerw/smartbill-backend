package com.smartbill.common.messaging;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * Marker that a consumer has handled an event. Written in the same transaction as the handler's
 * changes; the primary key makes a second, concurrent processing of the same event fail.
 * DDL: {@code classpath:db/smartbill-common/processed_events.sql}.
 */
@Entity
@Table(name = "processed_events")
public class ProcessedEvent {

    @Id
    @Column(name = "id", length = 140, nullable = false, updatable = false)
    private String id;

    @Column(name = "consumer", length = 100, nullable = false, updatable = false)
    private String consumer;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "event_id", length = 36, nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "event_type", length = 128, nullable = false, updatable = false)
    private String eventType;

    @Column(name = "processed_at", nullable = false, updatable = false)
    private Instant processedAt;

    protected ProcessedEvent() {
    }

    ProcessedEvent(String consumer, UUID eventId, String eventType, Instant processedAt) {
        this.id = key(consumer, eventId);
        this.consumer = consumer;
        this.eventId = eventId;
        this.eventType = eventType;
        this.processedAt = processedAt;
    }

    static String key(String consumer, UUID eventId) {
        return consumer + ":" + eventId;
    }

    public String getConsumer() {
        return consumer;
    }

    public UUID getEventId() {
        return eventId;
    }

    public String getEventType() {
        return eventType;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}
