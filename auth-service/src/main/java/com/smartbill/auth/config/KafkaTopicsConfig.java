package com.smartbill.auth.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;

/** Declares the auth topics; KafkaAdmin creates any that are missing (the broker never auto-creates). */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "smartbill.auth.topics", name = "create", havingValue = "true", matchIfMissing = true)
public class KafkaTopicsConfig {

    @Bean
    KafkaAdmin.NewTopics authTopics(AuthProperties properties,
                                    @org.springframework.beans.factory.annotation.Value("${spring.application.name}") String app) {
        AuthProperties.Topics topics = properties.getTopics();
        return new KafkaAdmin.NewTopics(
                topic(topics.getUserRegistered(), topics, null),
                // OTPs inside: keep for one day only.
                topic(topics.getPasswordResetRequested(), topics, "86400000"),
                topic(topics.getPasswordChanged(), topics, null),
                // Invitation links inside: keep for 7 days (the link lifetime) only.
                topic(topics.getInvitations(), topics, "604800000"),
                topic(topics.getCredentials(), topics, null),
                // OTPs inside: keep for one day only.
                topic(topics.getOtp(), topics, "86400000"),
                TopicBuilder.name(com.smartbill.common.messaging.DeadLetterTopics.of(topics.getStaff(), app))
                        .partitions(1).replicas(topics.getReplicationFactor()).build());
    }

    private static NewTopic topic(String name, AuthProperties.Topics topics, String retentionMs) {
        TopicBuilder builder = TopicBuilder.name(name).partitions(topics.getPartitions())
                .replicas(topics.getReplicationFactor());
        if (retentionMs != null) {
            builder.config("retention.ms", retentionMs);
        }
        return builder.build();
    }
}
