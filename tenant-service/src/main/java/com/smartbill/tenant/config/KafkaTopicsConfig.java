package com.smartbill.tenant.config;

import com.smartbill.common.messaging.DeadLetterTopics;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;

/** Topics this service produces, plus the dead-letter topic of each topic it consumes. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "smartbill.tenant.topics", name = "create", havingValue = "true", matchIfMissing = true)
public class KafkaTopicsConfig {

    @Bean
    KafkaAdmin.NewTopics tenantTopics(TenantProperties properties, @Value("${spring.application.name}") String app) {
        TenantProperties.Topics t = properties.getTopics();
        return new KafkaAdmin.NewTopics(
                TopicBuilder.name(t.getTenants()).partitions(t.getPartitions()).replicas(t.getReplicationFactor()).build(),
                TopicBuilder.name(t.getShops()).partitions(t.getPartitions()).replicas(t.getReplicationFactor()).build(),
                TopicBuilder.name(DeadLetterTopics.of(t.getUserRegistered(), app)).partitions(1)
                        .replicas(t.getReplicationFactor()).build());
    }
}
