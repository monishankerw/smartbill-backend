package com.smartbill.common.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbill.common.idempotency.IdempotencyRecord;
import com.smartbill.common.idempotency.IdempotencyService;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.transaction.PlatformTransactionManager;

/** {@code Idempotency-Key} support, enabled per service with {@code smartbill.idempotency.enabled=true}. */
@AutoConfiguration(beforeName = "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration")
@ConditionalOnClass(name = "jakarta.persistence.EntityManagerFactory")
@ConditionalOnProperty(prefix = "smartbill.idempotency", name = "enabled", havingValue = "true")
@AutoConfigurationPackage(basePackageClasses = IdempotencyRecord.class)
public class IdempotencyAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public IdempotencyService idempotencyService(EntityManagerFactory entityManagerFactory,
                                                 PlatformTransactionManager transactionManager, ObjectMapper objectMapper) {
        return new IdempotencyService(SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory),
                transactionManager, objectMapper);
    }
}
