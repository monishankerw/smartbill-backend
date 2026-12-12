package com.smartbill.common.config;

import com.smartbill.common.jpa.TenantIdentifierResolver;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;

/** Registers {@link TenantIdentifierResolver} with Hibernate in every JPA service. */
@AutoConfiguration(beforeName = "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration")
@ConditionalOnClass(name = {"org.hibernate.context.spi.CurrentTenantIdentifierResolver",
        "org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer"})
public class TenantJpaAutoConfiguration {

    @Bean
    HibernatePropertiesCustomizer smartBillTenantIdentifierResolver() {
        TenantIdentifierResolver resolver = new TenantIdentifierResolver();
        return properties -> properties.put("hibernate.tenant_identifier_resolver", resolver);
    }
}
