package com.smartbill.common.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * One row of the transactional outbox. Written in the same database transaction as the business
 * change, and sent to Kafka afterwards by {@link OutboxRelay}. The table DDL every service must
 * include in its own Flyway migration is {@code classpath:db/smartbill-common/outbox_events.sql}.
 */
@Entity
@Table(name = "outbox_events")
public class OutboxEvent {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", length = 36, nullable = false, updatable = false)
    private UUID id;

    @Column(name = "aggregate_type", length = 64, nullable = false, updatable = false)
    private String aggregateType;

    @Column(name = "aggregate_id", length = 64, nullable = false, updatable = false)
    private String aggregateId;

    @Column(name = "event_type", length = 128, nullable = false, updatable = false)
    private String eventType;

    @Column(name = "topic", length = 249, nullable = false, updatable = false)
    private String topic;

    @Column(name = "message_key", length = 255, nullable = false, updatable = false)
    private String messageKey;

    @Column(name = "tenant_id", length = 64, updatable = false)
    private String tenantId;

    @Column(name = "correlation_id", length = 64, updatable = false)
    private String correlationId;

    // No @Lob: MEDIUMTEXT is read as a (long) VARCHAR by both MySQL Connector/J and H2.
    @Column(name = "payload", columnDefinition = "mediumtext", nullable = false, updatable = false)
    private String payload;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", length = 16, nullable = false)
    private OutboxStatus status;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "last_error", length = 1000)
    private String lastError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "available_at", nullable = false)
    private Instant availableAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    protected OutboxEvent() {
    }

    OutboxEvent(UUID id, String aggregateType, String aggregateId, String eventType, String topic, String messageKey,
                String tenantId, String correlationId, String payload, Instant now) {
        this.id = id;
        this.aggregateType = aggregateType;
        this.aggregateId = aggregateId;
        this.eventType = eventType;
        this.topic = topic;
        this.messageKey = messageKey;
        this.tenantId = tenantId;
        this.correlationId = correlationId;
        this.payload = payload;
        this.status = OutboxStatus.PENDING;
        this.attempts = 0;
        this.createdAt = now;
        this.availableAt = now;
    }

    void markPublished(Instant now) {
        status = OutboxStatus.PUBLISHED;
        publishedAt = now;
        lastError = null;
    }

    void markFailedAttempt(String error, Instant nextAttemptAt, int maxAttempts) {
        attempts++;
        lastError = error == null ? null : error.substring(0, Math.min(error.length(), 1000));
        availableAt = nextAttemptAt;
        if (attempts >= maxAttempts) {
            status = OutboxStatus.FAILED;
        }
    }

    public UUID getId() {
        return id;
    }

    public String getAggregateType() {
        return aggregateType;
    }

    public String getAggregateId() {
        return aggregateId;
    }

    public String getEventType() {
        return eventType;
    }

    public String getTopic() {
        return topic;
    }

    public String getMessageKey() {
        return messageKey;
    }

    public String getTenantId() {
        return tenantId;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public String getPayload() {
        return payload;
    }

    public OutboxStatus getStatus() {
        return status;
    }

    public int getAttempts() {
        return attempts;
    }

    public String getLastError() {
        return lastError;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getAvailableAt() {
        return availableAt;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }
}
