package com.smartbill.gateway.filter;

import com.smartbill.common.correlation.CorrelationIdUtils;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * First filter in the chain. Accepts a safe incoming X-Correlation-Id or generates one, forwards it
 * to the downstream service, echoes it on the response (including 401/404/5xx errors produced by the
 * gateway itself) and stores it as an exchange attribute for logging and error bodies.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdWebFilter implements WebFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String correlationId = CorrelationIdUtils.resolve(
                exchange.getRequest().getHeaders().getFirst(CorrelationIdUtils.HEADER));
        ServerHttpRequest request = exchange.getRequest().mutate()
                .headers(headers -> headers.set(CorrelationIdUtils.HEADER, correlationId))
                .build();
        ServerWebExchange mutated = exchange.mutate().request(request).build();
        mutated.getAttributes().put(CorrelationIdUtils.REQUEST_ATTRIBUTE, correlationId);
        mutated.getResponse().getHeaders().set(CorrelationIdUtils.HEADER, correlationId);
        return chain.filter(mutated)
                .contextWrite(context -> context.put(CorrelationIdUtils.MDC_KEY, correlationId));
    }
}
