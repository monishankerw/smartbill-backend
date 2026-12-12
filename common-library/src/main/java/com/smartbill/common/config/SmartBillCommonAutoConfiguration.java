package com.smartbill.common.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbill.common.correlation.CorrelationIdFilter;
import com.smartbill.common.security.TenantContextFilter;
import com.smartbill.common.web.GlobalExceptionHandler;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/**
 * Wires the shared servlet components into every servlet-based SmartBill service. Nothing here
 * activates in the reactive gateway.
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass(name = "org.springframework.web.servlet.DispatcherServlet")
public class SmartBillCommonAutoConfiguration {

    /**
     * Spring Security's filter chain is registered at order -100; the tenant filter must run
     * after it so the JWT has already been verified.
     */
    public static final int TENANT_FILTER_ORDER = -100 + 10;

    @Bean
    @ConditionalOnProperty(prefix = "smartbill.common.correlation", name = "enabled", matchIfMissing = true)
    public FilterRegistrationBean<CorrelationIdFilter> smartBillCorrelationIdFilter() {
        FilterRegistrationBean<CorrelationIdFilter> registration = new FilterRegistrationBean<>(new CorrelationIdFilter());
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        registration.addUrlPatterns("/*");
        return registration;
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "jakarta.validation.ConstraintViolationException")
    static class ExceptionHandlingConfiguration {

        @Bean
        @ConditionalOnMissingBean
        GlobalExceptionHandler smartBillGlobalExceptionHandler() {
            return new GlobalExceptionHandler();
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.security.access.AccessDeniedException")
    static class SecurityExceptionConfiguration {

        @Bean
        @ConditionalOnMissingBean
        com.smartbill.common.web.SecurityExceptionAdvice smartBillSecurityExceptionAdvice() {
            return new com.smartbill.common.web.SecurityExceptionAdvice();
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken")
    @ConditionalOnProperty(prefix = "smartbill.common.tenant-filter", name = "enabled", matchIfMissing = true)
    static class TenantFilterConfiguration {

        @Bean
        FilterRegistrationBean<TenantContextFilter> smartBillTenantContextFilter(ObjectMapper objectMapper) {
            FilterRegistrationBean<TenantContextFilter> registration =
                    new FilterRegistrationBean<>(new TenantContextFilter(objectMapper));
            registration.setOrder(TENANT_FILTER_ORDER);
            registration.addUrlPatterns("/*");
            return registration;
        }
    }
}
