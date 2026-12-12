package com.smartbill.inventory.config;

import com.smartbill.common.messaging.DeadLetterTopics;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "smartbill.inventory.topics", name = "create", havingValue = "true", matchIfMissing = true)
public class KafkaTopicsConfig {

    @Bean
    KafkaAdmin.NewTopics inventoryTopics(InventoryProperties properties, @Value("${spring.application.name}") String app) {
        InventoryProperties.Topics t = properties.getTopics();
        return new KafkaAdmin.NewTopics(
                TopicBuilder.name(t.getStock()).partitions(t.getPartitions()).replicas(t.getReplicationFactor()).build(),
                TopicBuilder.name(t.getReservations()).partitions(t.getPartitions()).replicas(t.getReplicationFactor()).build(),
                TopicBuilder.name(DeadLetterTopics.of(t.getProducts(), app)).partitions(1).replicas(t.getReplicationFactor()).build(),
                TopicBuilder.name(DeadLetterTopics.of(t.getShops(), app)).partitions(1).replicas(t.getReplicationFactor()).build());
    }
}
