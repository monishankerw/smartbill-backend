package com.smartbill.gateway;

import com.smartbill.gateway.config.RateLimitConfig;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.ServerWebExchangeDecorator;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.net.InetSocketAddress;
import java.security.Principal;

class RateLimitKeyResolverTest {

    private final KeyResolver resolver = new RateLimitConfig().userOrIpKeyResolver();

    @Test
    void usesAuthenticatedUserWhenPresent() {
        MockServerWebExchange base = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/products"));
        ServerWebExchange withPrincipal = new ServerWebExchangeDecorator(base) {
            @Override
            @SuppressWarnings("unchecked")
            public <T extends Principal> Mono<T> getPrincipal() {
                return Mono.just((T) new TestingAuthenticationToken("user-7", "n/a"));
            }
        };
        StepVerifier.create(resolver.resolve(withPrincipal)).expectNext("user:user-7").verifyComplete();
    }

    @Test
    void fallsBackToClientIp() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/auth/login")
                .remoteAddress(new InetSocketAddress("203.0.113.9", 51000)));
        StepVerifier.create(resolver.resolve(exchange)).expectNext("ip:203.0.113.9").verifyComplete();
    }
}
