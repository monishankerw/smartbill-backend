package com.smartbill.auth.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbill.common.security.InternalApi;
import com.smartbill.common.security.JsonSecurityErrorHandlers;
import com.smartbill.common.security.SmartBillJwtAuthenticationConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.config.annotation.web.configurers.OAuth2AuthorizationServerConfigurer;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.RequestMatcher;

import java.util.List;

/**
 * Two filter chains.
 * <ol>
 *   <li>Spring Authorization Server endpoints ({@code /oauth2/token}, {@code /oauth2/jwks},
 *       {@code /.well-known/oauth-authorization-server}, ...), used for the JWKS and for
 *       service-to-service {@code client_credentials} tokens.</li>
 *   <li>The REST API: public sign-up / sign-in / reset endpoints and JWT-protected self-service
 *       endpoints. Stateless, no CSRF (no cookies), JSON 401/403 bodies.</li>
 * </ol>
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    static final String[] PUBLIC_API = {
            "/api/v1/auth/register", "/api/v1/auth/login", "/api/v1/auth/refresh", "/api/v1/auth/logout",
            "/api/v1/auth/forgot-password", "/api/v1/auth/verify-otp", "/api/v1/auth/reset-password",
            "/api/v1/auth/accept-invitation"};

    @Bean
    @Order(1)
    SecurityFilterChain authorizationServerChain(HttpSecurity http, ObjectMapper objectMapper) throws Exception {
        OAuth2AuthorizationServerConfigurer authorizationServer = OAuth2AuthorizationServerConfigurer.authorizationServer();
        RequestMatcher endpoints = authorizationServer.getEndpointsMatcher();
        http
                .securityMatcher(endpoints)
                .with(authorizationServer, Customizer.withDefaults())
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .csrf(csrf -> csrf.ignoringRequestMatchers(endpoints))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(JsonSecurityErrorHandlers.authenticationEntryPoint(objectMapper)));
        return http.build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain apiChain(HttpSecurity http, ObjectMapper objectMapper) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable())
                .logout(logout -> logout.disable())
                .requestCache(cache -> cache.disable())
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(HttpMethod.POST, PUBLIC_API).permitAll()
                            .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                            .requestMatchers("/error").permitAll()
                            .requestMatchers("/v3/api-docs", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll();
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

    /** BCrypt by default, behind a delegating encoder so hashes can be upgraded later. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    /** Persists client-credentials authorizations (needed for revocation and introspection). */
    @Bean
    OAuth2AuthorizationService authorizationService(JdbcTemplate jdbcTemplate, RegisteredClientRepository clients) {
        return new JdbcOAuth2AuthorizationService(jdbcTemplate, clients);
    }

    /** Service tokens get the same {@code kid} header and audience as user tokens. */
    @Bean
    OAuth2TokenCustomizer<JwtEncodingContext> serviceTokenCustomizer(JwtKeyConfig.SigningKeys keys,
                                                                     AuthProperties properties) {
        return context -> {
            context.getJwsHeader().keyId(keys.activeKeyId());
            context.getClaims().audience(List.of(properties.getAudience())).claim("token_use", "service");
        };
    }
}
