package com.smartbill.user.config;

import com.smartbill.common.messaging.DeadLetterTopics;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;

/** The staff topic this service produces, plus dead-letter topics for everything it consumes. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "smartbill.user.topics", name = "create", havingValue = "true", matchIfMissing = true)
public class KafkaTopicsConfig {

    @Bean
    KafkaAdmin.NewTopics userTopics(UserProperties properties, @Value("${spring.application.name}") String app) {
        UserProperties.Topics t = properties.getTopics();
        return new KafkaAdmin.NewTopics(
                TopicBuilder.name(t.getStaff()).partitions(t.getPartitions()).replicas(t.getReplicationFactor()).build(),
                TopicBuilder.name(t.getAuthCredentials()).partitions(t.getPartitions()).replicas(t.getReplicationFactor()).build(),
                TopicBuilder.name(DeadLetterTopics.of(t.getUserRegistered(), app)).partitions(1).replicas(t.getReplicationFactor()).build(),
                TopicBuilder.name(DeadLetterTopics.of(t.getAuthCredentials(), app)).partitions(1).replicas(t.getReplicationFactor()).build(),
                TopicBuilder.name(DeadLetterTopics.of(t.getShops(), app)).partitions(1).replicas(t.getReplicationFactor()).build());
    }
}
