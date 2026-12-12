package com.smartbill.gateway.filter;

import com.smartbill.gateway.config.SmartBillGatewayProperties;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * Removes identity headers a client could use to impersonate a tenant or user (X-Tenant-Id and
 * friends) from every proxied request. Downstream services derive identity only from the JWT, so
 * this is defence in depth. X-Shop-Id is kept: services check it against the token's shop_ids claim.
 */
@Component
public class HeaderSanitizingGlobalFilter implements GlobalFilter, Ordered {

    private final List<String> headersToStrip;

    public HeaderSanitizingGlobalFilter(SmartBillGatewayProperties properties) {
        this.headersToStrip = List.copyOf(properties.getStripRequestHeaders());
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        boolean present = headersToStrip.stream().anyMatch(exchange.getRequest().getHeaders()::containsKey);
        if (!present) {
            return chain.filter(exchange);
        }
        ServerHttpRequest request = exchange.getRequest().mutate()
                .headers(headers -> headersToStrip.forEach(headers::remove))
                .build();
        return chain.filter(exchange.mutate().request(request).build());
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
