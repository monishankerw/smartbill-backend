package com.smartbill.inventory.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbill.common.security.InternalApi;
import com.smartbill.common.security.JsonSecurityErrorHandlers;
import com.smartbill.common.security.SmartBillJwtAuthenticationConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Zero-trust resource server: every API call needs a valid SmartBill JWT (verified again here, not
 * only at the gateway). Authorisation is per method ({@code @PreAuthorize}); the tenant always comes
 * from the token via TenantContextFilter. {@code /internal/**} accepts only service tokens.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, ObjectMapper objectMapper) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable())
                .logout(logout -> logout.disable())
                .requestCache(cache -> cache.disable())
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info", "/error").permitAll();
                    // OpenAPI docs (disable with API_DOCS_ENABLED=false in production).
                    auth.requestMatchers("/v3/api-docs", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll();
                    InternalApi.authorize(auth);
                    auth.anyRequest().authenticated();
                })
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(new SmartBillJwtAuthenticationConverter()))
                        .authenticationEntryPoint(JsonSecurityErrorHandlers.authenticationEntryPoint(objectMapper))
                        .accessDeniedHandler(JsonSecurityErrorHandlers.accessDeniedHandler(objectMapper)))
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(JsonSecurityErrorHandlers.authenticationEntryPoint(objectMapper))
                        .accessDeniedHandler(JsonSecurityErrorHandlers.accessDeniedHandler(objectMapper)));
        return http.build();
    }
}
