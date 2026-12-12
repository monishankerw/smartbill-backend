package com.smartbill.gateway.security;

import com.smartbill.common.exception.ErrorCode;
import com.smartbill.gateway.config.SmartBillGatewayProperties;
import com.smartbill.gateway.error.ErrorResponseWriter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import org.springframework.security.web.server.savedrequest.NoOpServerRequestCache;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

/**
 * Edge security. Every request needs a valid RS256 JWT, verified against the authorization server's
 * JWKS (spring.security.oauth2.resourceserver.jwt.jwk-set-uri) with issuer and expiry checks, except
 * CORS preflights, the configured public paths and health probes. The gateway is stateless: no
 * session, no CSRF (no cookies are used), and every rejection is a JSON ApiResponse.
 */
@Configuration(proxyBeanMethods = false)
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    SecurityWebFilterChain gatewaySecurity(ServerHttpSecurity http, SmartBillGatewayProperties properties,
                                           CorsConfigurationSource corsConfigurationSource,
                                           ServerAuthenticationEntryPoint entryPoint,
                                           ServerAccessDeniedHandler accessDeniedHandler) {
        String[] publicPaths = properties.getPublicPaths().toArray(String[]::new);
        String[] publicGetPaths = properties.getPublicGetPaths().toArray(String[]::new);
        http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable)
                .requestCache(cache -> cache.requestCache(NoOpServerRequestCache.getInstance()))
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .authorizeExchange(exchanges -> {
                    // Backend-to-backend APIs are never reachable through the public gateway.
                    exchanges.pathMatchers("/internal/**").denyAll();
                    exchanges.pathMatchers(HttpMethod.OPTIONS).permitAll();
                    exchanges.pathMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll();
                    if (publicPaths.length > 0) {
                        exchanges.pathMatchers(publicPaths).permitAll();
                    }
                    if (publicGetPaths.length > 0) {
                        exchanges.pathMatchers(HttpMethod.GET, publicGetPaths).permitAll();
                    }
                    exchanges.anyExchange().authenticated();
                })
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(Customizer.withDefaults())
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler));
        return http.build();
    }

    @Bean
    ServerAuthenticationEntryPoint jsonAuthenticationEntryPoint(ErrorResponseWriter writer) {
        return (exchange, ex) -> {
            exchange.getResponse().getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            ErrorCode code = ex instanceof OAuth2AuthenticationException ? ErrorCode.INVALID_TOKEN : ErrorCode.UNAUTHORIZED;
            return writer.write(exchange, code, null);
        };
    }

    @Bean
    ServerAccessDeniedHandler jsonAccessDeniedHandler(ErrorResponseWriter writer) {
        return (exchange, denied) -> writer.write(exchange, ErrorCode.FORBIDDEN, null);
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(SmartBillGatewayProperties properties) {
        SmartBillGatewayProperties.Cors cors = properties.getCors();
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(cors.getAllowedOrigins());
        configuration.setAllowedMethods(cors.getAllowedMethods());
        configuration.setAllowedHeaders(cors.getAllowedHeaders());
        configuration.setExposedHeaders(cors.getExposedHeaders());
        configuration.setAllowCredentials(cors.isAllowCredentials());
        configuration.setMaxAge(cors.getMaxAge());
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
