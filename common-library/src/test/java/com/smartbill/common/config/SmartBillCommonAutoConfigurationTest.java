package com.smartbill.common.config;

import com.smartbill.common.web.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ReactiveWebApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.web.servlet.FilterRegistrationBean;

import static org.assertj.core.api.Assertions.assertThat;

class SmartBillCommonAutoConfigurationTest {

    private final WebApplicationContextRunner servlet = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class,
                    SmartBillCommonAutoConfiguration.class));

    @Test
    void registersFiltersAndHandlerInServletApps() {
        servlet.run(context -> {
            assertThat(context).hasSingleBean(GlobalExceptionHandler.class);
            assertThat(context).hasBean("smartBillCorrelationIdFilter");
            assertThat(context).hasBean("smartBillTenantContextFilter");
            FilterRegistrationBean<?> tenant = context.getBean("smartBillTenantContextFilter", FilterRegistrationBean.class);
            assertThat(tenant.getOrder()).isGreaterThan(-100);
        });
    }

    @Test
    void tenantFilterCanBeDisabled() {
        servlet.withPropertyValues("smartbill.common.tenant-filter.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean("smartBillTenantContextFilter"));
    }

    @Test
    void staysOutOfReactiveApps() {
        new ReactiveWebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(SmartBillCommonAutoConfiguration.class))
                .run(context -> assertThat(context).doesNotHaveBean(GlobalExceptionHandler.class)
                        .doesNotHaveBean("smartBillCorrelationIdFilter"));
    }
}
