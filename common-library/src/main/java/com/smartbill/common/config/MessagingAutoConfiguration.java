package com.smartbill.common.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbill.common.exception.ForbiddenException;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.common.messaging.DeadLetterTopics;
import com.smartbill.common.messaging.IdempotentEventProcessor;
import com.smartbill.common.messaging.IncomingEventReader;
import com.smartbill.common.messaging.MalformedEventException;
import com.smartbill.common.messaging.MessagingProperties;
import com.smartbill.common.messaging.ProcessedEvent;
import jakarta.persistence.EntityManagerFactory;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.converter.ConversionException;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Event consumption support, enabled with {@code smartbill.messaging.enabled=true}: the
 * {@link ProcessedEvent} entity, {@link IdempotentEventProcessor}, {@link IncomingEventReader}, and a
 * Kafka error handler that retries with exponential backoff and then publishes the record to
 * {@code <topic>.<application>.DLT}. Malformed or invalid events skip the retries.
 */
@AutoConfiguration(
        beforeName = "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration",
        afterName = "org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration")
@ConditionalOnClass(name = {"jakarta.persistence.EntityManagerFactory", "org.springframework.kafka.core.KafkaTemplate"})
@ConditionalOnProperty(prefix = "smartbill.messaging", name = "enabled", havingValue = "true")
@AutoConfigurationPackage(basePackageClasses = ProcessedEvent.class)
@EnableConfigurationProperties(MessagingProperties.class)
public class MessagingAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public IncomingEventReader incomingEventReader(ObjectMapper objectMapper) {
        return new IncomingEventReader(objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public IdempotentEventProcessor idempotentEventProcessor(EntityManagerFactory entityManagerFactory,
                                                             PlatformTransactionManager transactionManager) {
        return new IdempotentEventProcessor(SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory),
                new TransactionTemplate(transactionManager));
    }

    @Configuration(proxyBeanMethods = false)
    static class ErrorHandling {

        @Bean
        @ConditionalOnBean(KafkaTemplate.class)
        @ConditionalOnMissingBean(CommonErrorHandler.class)
        @SuppressWarnings("unchecked")
        CommonErrorHandler smartBillKafkaErrorHandler(KafkaTemplate<?, ?> kafkaTemplate, MessagingProperties properties,
                                                      @Value("${spring.application.name}") String applicationName) {
            DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                    (KafkaOperations<Object, Object>) kafkaTemplate,
                    (record, exception) -> new TopicPartition(DeadLetterTopics.of(record.topic(), applicationName), -1));
            ExponentialBackOffWithMaxRetries backOff = new ExponentialBackOffWithMaxRetries(properties.getMaxRetries());
            backOff.setInitialInterval(properties.getInitialInterval().toMillis());
            backOff.setMultiplier(2.0);
            backOff.setMaxInterval(properties.getMaxInterval().toMillis());
            DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, backOff);
            handler.addNotRetryableExceptions(MalformedEventException.class, ValidationException.class,
                    ForbiddenException.class, DeserializationException.class, ConversionException.class);
            return handler;
        }
    }
}
