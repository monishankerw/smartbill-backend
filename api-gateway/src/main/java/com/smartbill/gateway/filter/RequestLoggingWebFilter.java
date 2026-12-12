package com.smartbill.gateway.filter;

import com.smartbill.common.correlation.CorrelationIdUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.util.concurrent.TimeUnit;

/**
 * One access-log line per request, written when the response is committed so the final status is
 * known, including errors rendered by the global error handler. Logs method, path (no query string,
 * which may carry personal data), status, latency, route, client IP and correlation ID; never headers.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class RequestLoggingWebFilter implements WebFilter {

    private static final Logger log = LoggerFactory.getLogger("com.smartbill.gateway.access");

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        long startNanos = System.nanoTime();
        exchange.getResponse().beforeCommit(() -> {
            logRequest(exchange, startNanos, null);
            return Mono.empty();
        });
        return chain.filter(exchange)
                .doOnCancel(() -> logRequest(exchange, startNanos, "cancelled by client"));
    }

    private void logRequest(ServerWebExchange exchange, long startNanos, String note) {
        long tookMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
        HttpStatusCode status = exchange.getResponse().getStatusCode();
        Route route = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
        InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
        log.info("{} {} -> {} in {} ms [route={}, client={}, correlationId={}]{}",
                exchange.getRequest().getMethod(),
                exchange.getRequest().getPath().value(),
                status != null ? status.value() : "-",
                tookMs,
                route != null ? route.getId() : "-",
                remote != null && remote.getAddress() != null ? remote.getAddress().getHostAddress() : "-",
                exchange.getAttribute(CorrelationIdUtils.REQUEST_ATTRIBUTE),
                note != null ? " " + note : "");
    }
}
