package com.smartbill.common.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbill.common.outbox.KafkaOutboxMessageSender;
import com.smartbill.common.outbox.OutboxEvent;
import com.smartbill.common.outbox.OutboxEventPublisher;
import com.smartbill.common.outbox.OutboxMessageSender;
import com.smartbill.common.outbox.OutboxProperties;
import com.smartbill.common.outbox.OutboxRelay;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Transactional outbox, enabled per service with {@code smartbill.outbox.enabled=true}. Registers
 * the {@link OutboxEvent} entity package for scanning, the {@link OutboxEventPublisher}, and, when
 * a {@link KafkaTemplate} exists, the Kafka sender and background {@link OutboxRelay}.
 */
@AutoConfiguration(
        beforeName = "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration",
        afterName = "org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration")
@ConditionalOnClass(name = {"jakarta.persistence.EntityManagerFactory",
        "org.springframework.orm.jpa.SharedEntityManagerCreator"})
@ConditionalOnProperty(prefix = "smartbill.outbox", name = "enabled", havingValue = "true")
@AutoConfigurationPackage(basePackageClasses = OutboxEvent.class)
@EnableConfigurationProperties(OutboxProperties.class)
public class OutboxAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public OutboxEventPublisher outboxEventPublisher(EntityManagerFactory entityManagerFactory,
                                                    ObjectMapper objectMapper) {
        return new OutboxEventPublisher(shared(entityManagerFactory), objectMapper);
    }

    @Bean
    @ConditionalOnBean(OutboxMessageSender.class)
    @ConditionalOnMissingBean
    public OutboxRelay outboxRelay(EntityManagerFactory entityManagerFactory,
                                   PlatformTransactionManager transactionManager,
                                   OutboxMessageSender sender, OutboxProperties properties) {
        return new OutboxRelay(shared(entityManagerFactory), new TransactionTemplate(transactionManager), sender,
                properties.getRelay());
    }

    private static EntityManager shared(EntityManagerFactory entityManagerFactory) {
        return SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory);
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.kafka.core.KafkaTemplate")
    static class KafkaSenderConfiguration {

        @Bean
        @ConditionalOnBean(KafkaTemplate.class)
        @ConditionalOnMissingBean(OutboxMessageSender.class)
        @SuppressWarnings("unchecked")
        OutboxMessageSender kafkaOutboxMessageSender(KafkaTemplate<?, ?> kafkaTemplate, OutboxProperties properties) {
            return new KafkaOutboxMessageSender((KafkaTemplate<Object, Object>) kafkaTemplate,
                    properties.getRelay().getSendTimeout());
        }
    }
}
