package com.smartbill.common.messaging;

import com.smartbill.common.exception.ValidationException;
import com.smartbill.common.tenant.TenantContext;
import com.smartbill.common.util.IndianStates;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.ListenerExecutionFailedException;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.application.name=test-consumer",
        "spring.datasource.url=jdbc:h2:mem:messaging;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:db/smartbill-common/processed_events.sql",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.properties.hibernate.type.preferred_instant_jdbc_type=TIMESTAMP",
        "spring.kafka.bootstrap-servers=localhost:9",
        "smartbill.messaging.enabled=true"
})
class MessagingIntegrationTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApp {
    }

    @Autowired
    private IdempotentEventProcessor processor;
    @Autowired
    private IncomingEventReader reader;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private CommonErrorHandler errorHandler;

    @BeforeEach
    void clean() {
        jdbc.update("delete from processed_events");
    }

    private static String envelope(UUID eventId, String tenantId) {
        return """
                {"eventId":"%s","eventType":"test.thing-happened","version":1,"tenantId":%s,
                 "aggregateType":"thing","aggregateId":"t-1","occurredAt":"2026-12-12T10:00:00Z",
                 "correlationId":"corr-12345678","payload":{"name":"widget","quantity":2}}"""
                .formatted(eventId, tenantId == null ? "null" : '"' + tenantId + '"');
    }

    record Thing(String name, int quantity) {
    }

    @Test
    void readsEnvelopeAndTypedPayload() {
        UUID id = UUID.randomUUID();
        IncomingEvent event = reader.read(envelope(id, "tenant-a"));
        assertThat(event.eventId()).isEqualTo(id);
        assertThat(event.eventType()).isEqualTo("test.thing-happened");
        assertThat(event.tenantId()).isEqualTo("tenant-a");
        assertThat(event.payload(Thing.class)).isEqualTo(new Thing("widget", 2));
    }

    @Test
    void rejectsMalformedMessages() {
        assertThatThrownBy(() -> reader.read("not json")).isInstanceOf(MalformedEventException.class);
        assertThatThrownBy(() -> reader.read("{\"eventType\":\"x\",\"payload\":{}}")).isInstanceOf(MalformedEventException.class);
        assertThatThrownBy(() -> reader.read("{\"eventId\":\"" + UUID.randomUUID() + "\",\"eventType\":\"x\"}"))
                .isInstanceOf(MalformedEventException.class);
    }

    @Test
    void handlerRunsOnceWithTheEventTenantAsContext() {
        IncomingEvent event = reader.read(envelope(UUID.randomUUID(), "tenant-a"));
        List<String> seenTenants = new ArrayList<>();

        assertThat(processor.process("test-consumer", event,
                e -> seenTenants.add(TenantContext.requireTenantId()))).isTrue();
        assertThat(processor.process("test-consumer", event,
                e -> seenTenants.add(TenantContext.requireTenantId()))).isFalse();
        assertThat(processor.process("other-consumer", event, e -> seenTenants.add("other"))).isTrue();

        assertThat(seenTenants).containsExactly("tenant-a", "other");
        assertThat(TenantContext.current()).as("context restored").isEmpty();
        assertThat(jdbc.queryForObject("select count(*) from processed_events", Integer.class)).isEqualTo(2);
    }

    @Test
    void failedHandlerLeavesNoMarkerSoTheRetryRunsAgain() {
        IncomingEvent event = reader.read(envelope(UUID.randomUUID(), null));
        assertThatThrownBy(() -> processor.process("test-consumer", event, e -> {
            throw new IllegalStateException("database blip");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("select count(*) from processed_events", Integer.class)).isZero();
        assertThat(processor.process("test-consumer", event, e -> { })).isTrue();
    }

    @Test
    void errorHandlerSkipsRetriesForPermanentFailures() {
        assertThat(errorHandler).isInstanceOf(DefaultErrorHandler.class);
        DefaultErrorHandler handler = (DefaultErrorHandler) errorHandler;
        var classifier = new Object() {
            boolean retryable(Exception e) {
                try {
                    var method = org.springframework.kafka.listener.ExceptionClassifier.class
                            .getDeclaredMethod("getClassifier");
                    method.setAccessible(true);
                    @SuppressWarnings("unchecked")
                    var c = (org.springframework.classify.BinaryExceptionClassifier) method.invoke(handler);
                    return c.classify(e);
                } catch (ReflectiveOperationException ex) {
                    throw new IllegalStateException(ex);
                }
            }
        };
        ConsumerRecord<String, String> record = new ConsumerRecord<>("t", 0, 0, "k", "v");
        assertThat(classifier.retryable(new ListenerExecutionFailedException("x", new MalformedEventException("bad"))))
                .isFalse();
        assertThat(classifier.retryable(new ListenerExecutionFailedException("x", new ValidationException("bad"))))
                .isFalse();
        assertThat(classifier.retryable(new ListenerExecutionFailedException("x", new IllegalStateException("blip"))))
                .isTrue();
        assertThat(record.topic()).isEqualTo("t");
        assertThat(DeadLetterTopics.of("smartbill.auth.user-registered", "tenant-service"))
                .isEqualTo("smartbill.auth.user-registered.tenant-service.DLT");
    }

    @Test
    void indianStateCodes() {
        assertThat(IndianStates.codeForName("Maharashtra")).contains("27");
        assertThat(IndianStates.codeForName(" tamil nadu ")).contains("33");
        assertThat(IndianStates.codeForName("Jammu & Kashmir")).contains("01");
        assertThat(IndianStates.codeForName("Atlantis")).isEmpty();
        assertThat(IndianStates.codeFromGstin("29ABCDE1234F1Z5")).contains("29");
        assertThat(IndianStates.codeFromGstin("99ABCDE1234F1Z5")).isEmpty();
        assertThat(IndianStates.nameForCode("07")).contains("Delhi");
    }
}
