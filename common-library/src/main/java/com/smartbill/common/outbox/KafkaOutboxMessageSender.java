package com.smartbill.common.outbox;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.core.KafkaTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Sends outbox rows to Kafka with the envelope JSON as value, the aggregate ID as key and
 * {@code eventId}, {@code eventType}, {@code tenantId} and {@code X-Correlation-Id} as headers.
 */
public class KafkaOutboxMessageSender implements OutboxMessageSender {

    private final KafkaTemplate<Object, Object> kafkaTemplate;
    private final Duration sendTimeout;

    public KafkaOutboxMessageSender(KafkaTemplate<Object, Object> kafkaTemplate, Duration sendTimeout) {
        this.kafkaTemplate = kafkaTemplate;
        this.sendTimeout = sendTimeout;
    }

    @Override
    public void send(OutboxEvent event) throws Exception {
        ProducerRecord<Object, Object> record =
                new ProducerRecord<>(event.getTopic(), event.getMessageKey(), event.getPayload());
        header(record, "eventId", event.getId().toString());
        header(record, "eventType", event.getEventType());
        header(record, "tenantId", event.getTenantId());
        header(record, "X-Correlation-Id", event.getCorrelationId());
        kafkaTemplate.send(record).get(sendTimeout.toMillis(), TimeUnit.MILLISECONDS);
    }

    private static void header(ProducerRecord<Object, Object> record, String name, String value) {
        if (value != null) {
            record.headers().add(name, value.getBytes(StandardCharsets.UTF_8));
        }
    }
}
