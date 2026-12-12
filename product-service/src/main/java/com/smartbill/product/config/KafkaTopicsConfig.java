package com.smartbill.product.config;

import com.smartbill.common.messaging.DeadLetterTopics;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "smartbill.product.topics", name = "create", havingValue = "true", matchIfMissing = true)
public class KafkaTopicsConfig {

    @Bean
    KafkaAdmin.NewTopics productTopics(ProductProperties properties, @Value("${spring.application.name}") String app) {
        ProductProperties.Topics t = properties.getTopics();
        return new KafkaAdmin.NewTopics(
                TopicBuilder.name(t.getProducts()).partitions(t.getPartitions()).replicas(t.getReplicationFactor()).build(),
                TopicBuilder.name(DeadLetterTopics.of(t.getTenants(), app)).partitions(1)
                        .replicas(t.getReplicationFactor()).build());
    }
}
