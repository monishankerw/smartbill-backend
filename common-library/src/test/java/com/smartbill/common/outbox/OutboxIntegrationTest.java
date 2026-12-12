package com.smartbill.common.outbox;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Runs the outbox against H2 in MySQL mode, with the published DDL and Hibernate schema validation,
 * and a fake sender instead of Kafka.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:outbox;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:db/smartbill-common/outbox_events.sql",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.properties.hibernate.type.preferred_instant_jdbc_type=TIMESTAMP",
        "smartbill.outbox.enabled=true",
        "smartbill.outbox.relay.enabled=false",
        "smartbill.outbox.relay.max-attempts=3",
        "smartbill.outbox.relay.initial-backoff=0s"
})
class OutboxIntegrationTest {

    record SampleEvent(String name, int quantity) {
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApp {
    }

    /** Records what was "sent"; fails while {@code failuresLeft} is positive. */
    static class FakeSender implements OutboxMessageSender {
        final List<OutboxEvent> sent = new CopyOnWriteArrayList<>();
        final AtomicInteger failuresLeft = new AtomicInteger();

        @Override
        public void send(OutboxEvent event) {
            if (failuresLeft.getAndDecrement() > 0) {
                throw new IllegalStateException("broker down");
            }
            sent.add(event);
        }
    }

    @TestConfiguration
    static class SenderConfig {
        @Bean
        FakeSender fakeSender() {
            return new FakeSender();
        }
    }

    @Autowired
    private OutboxEventPublisher publisher;
    @Autowired
    private OutboxRelay relay;
    @Autowired
    private FakeSender sender;
    @Autowired
    private TransactionTemplate tx;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        jdbc.update("delete from outbox_events");
        sender.sent.clear();
        sender.failuresLeft.set(0);
    }

    private void publish(String name) {
        tx.executeWithoutResult(s -> publisher.publish("smartbill.test.sample", "sample", "agg-" + name,
                "test.sample-created", 1, "tenant-a", new SampleEvent(name, 3)));
    }

    @Test
    void publishRequiresAnOpenTransaction() {
        assertThatThrownBy(() -> publisher.publish("t", "a", "1", "e", 1, null, Map.of("k", "v")))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void rolledBackChangesLeaveNoEvent() {
        tx.executeWithoutResult(status -> {
            publisher.publish("t", "a", "1", "e", 1, null, Map.of("k", "v"));
            status.setRollbackOnly();
        });
        assertThat(jdbc.queryForObject("select count(*) from outbox_events", Integer.class)).isZero();
    }

    @Test
    void relaySendsInOrderWithEnvelopeAndMarksPublished() {
        publish("first");
        publish("second");

        assertThat(relay.relayOnce()).isEqualTo(2);

        assertThat(sender.sent).extracting(OutboxEvent::getAggregateId).containsExactly("agg-first", "agg-second");
        OutboxEvent first = sender.sent.get(0);
        assertThat(first.getMessageKey()).isEqualTo("agg-first");
        assertThat(first.getPayload()).contains("\"eventType\":\"test.sample-created\"", "\"version\":1",
                "\"tenantId\":\"tenant-a\"", "\"payload\":{\"name\":\"first\",\"quantity\":3}",
                "\"eventId\":\"" + first.getId() + "\"");
        assertThat(jdbc.queryForList("select status from outbox_events", String.class)).containsOnly("PUBLISHED");
        assertThat(relay.relayOnce()).as("nothing left").isZero();
    }

    @Test
    void failureStopsTheBatchRetriesAndEventuallyGivesUp() {
        publish("a");
        publish("b");
        sender.failuresLeft.set(1);

        assertThat(relay.relayOnce()).isZero();
        assertThat(sender.sent).isEmpty();
        Map<String, Object> row = jdbc.queryForMap("select attempts, status, last_error from outbox_events where aggregate_id = 'agg-a'");
        assertThat(row.get("attempts")).isEqualTo(1);
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(row.get("last_error").toString()).contains("broker down");

        assertThat(relay.relayOnce()).isEqualTo(2);
        assertThat(sender.sent).extracting(OutboxEvent::getAggregateId).containsExactly("agg-a", "agg-b");

        publish("doomed");
        sender.failuresLeft.set(10);
        relay.relayOnce();
        relay.relayOnce();
        relay.relayOnce();
        assertThat(jdbc.queryForObject("select status from outbox_events where aggregate_id = 'agg-doomed'",
                String.class)).isEqualTo("FAILED");
        assertThat(relay.relayOnce()).as("failed rows are not retried").isZero();
    }

    @Test
    void backoffGrowsExponentiallyUpToTheCap() {
        OutboxProperties.Relay settings = new OutboxProperties.Relay();
        settings.setInitialBackoff(java.time.Duration.ofSeconds(1));
        settings.setMaxBackoff(java.time.Duration.ofSeconds(10));
        OutboxRelay standalone = new OutboxRelay(null, null, e -> { }, settings);
        assertThat(standalone.backoff(1)).hasSeconds(1);
        assertThat(standalone.backoff(3)).hasSeconds(4);
        assertThat(standalone.backoff(30)).hasSeconds(10);
    }

    @Test
    void purgeDeletesOnlyOldPublishedRows() {
        publish("old");
        relay.relayOnce();
        jdbc.update("update outbox_events set published_at = timestampadd(DAY, -30, published_at)");
        publish("pending");
        assertThat(relay.purgePublished()).isEqualTo(1);
        assertThat(jdbc.queryForList("select aggregate_id from outbox_events", String.class)).containsExactly("agg-pending");
    }
}
