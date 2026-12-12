package com.smartbill.tenant;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.ActiveProfiles;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the real Kafka path against an in-JVM KRaft broker (no Docker): registration event in →
 * idempotent listener → tenant and shop rows → outbox relay → {@code smartbill.tenant.shops};
 * and a poison message → retries skipped → {@code ...tenant-service.DLT}.
 */
@SpringBootTest(properties = {
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        "spring.kafka.listener.auto-startup=true",
        "spring.kafka.consumer.auto-offset-reset=earliest",
        "spring.datasource.url=jdbc:h2:mem:tenant-kafka;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "smartbill.outbox.relay.enabled=true",
        "smartbill.outbox.relay.poll-interval=200ms",
        "smartbill.messaging.max-retries=1",
        "smartbill.messaging.initial-interval=100ms",
        "smartbill.tenant.topics.create=true"
})
@EmbeddedKafka(kraft = true, partitions = 1, topics = "smartbill.auth.user-registered")
@ActiveProfiles("test")
class TenantKafkaEndToEndTest {

    private static final String DLT = "smartbill.auth.user-registered.tenant-service.DLT";

    @Autowired
    private KafkaTemplate<Object, Object> kafka;
    @Autowired
    private EmbeddedKafkaBroker broker;
    @Autowired
    private JdbcTemplate jdbc;

    private Consumer<String, String> consumer(String... topics) {
        Map<String, Object> props = KafkaTestUtils.consumerProps("test-" + UUID.randomUUID(), "false", broker);
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        Consumer<String, String> consumer = new DefaultKafkaConsumerFactory<>(props, new StringDeserializer(),
                new StringDeserializer()).createConsumer();
        consumer.subscribe(List.of(topics));
        return consumer;
    }

    private static List<ConsumerRecord<String, String>> pollUntil(Consumer<String, String> consumer,
                                                                 java.util.function.Predicate<ConsumerRecord<String, String>> match) {
        List<ConsumerRecord<String, String>> matched = new ArrayList<>();
        long deadline = System.currentTimeMillis() + 30_000;
        while (matched.isEmpty() && System.currentTimeMillis() < deadline) {
            ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(500));
            records.forEach(r -> {
                if (match.test(r)) {
                    matched.add(r);
                }
            });
        }
        return matched;
    }

    @Test
    void registrationFlowsThroughKafkaAndPoisonMessagesAreDeadLettered() throws Exception {
        TestSupport.Fixture f = new TestSupport.Fixture();
        kafka.send("smartbill.auth.user-registered", f.ownerId,
                TestSupport.userRegisteredJson(f.tenantId, f.ownerId, "Kafka Mart", "07ABCDE1234F1Z5")).get();

        try (Consumer<String, String> shops = consumer("smartbill.tenant.shops")) {
            List<ConsumerRecord<String, String>> created = pollUntil(shops, r -> r.value().contains(f.tenantId));
            assertThat(created).as("shop-created published via the outbox relay").hasSize(1);
            ConsumerRecord<String, String> record = created.getFirst();
            assertThat(new String(record.headers().lastHeader("eventType").value(), StandardCharsets.UTF_8))
                    .isEqualTo("tenant.shop-created");
            assertThat(new String(record.headers().lastHeader("tenantId").value(), StandardCharsets.UTF_8))
                    .isEqualTo(f.tenantId);
            assertThat(record.value()).contains("\"stateCode\":\"07\"");
        }
        assertThat(jdbc.queryForObject("select count(*) from tenants where id = ?", Integer.class, f.tenantId)).isEqualTo(1);

        kafka.send("smartbill.auth.user-registered", "poison", "this is not an event envelope").get();
        try (Consumer<String, String> dlt = consumer(DLT)) {
            List<ConsumerRecord<String, String>> dead = pollUntil(dlt, r -> r.value().contains("not an event envelope"));
            assertThat(dead).hasSize(1);
            assertThat(dead.getFirst().headers().lastHeader("kafka_dlt-exception-fqcn")).isNotNull();
        }
    }
}
