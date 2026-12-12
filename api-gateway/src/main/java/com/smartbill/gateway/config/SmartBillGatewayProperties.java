package com.smartbill.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** SmartBill-specific gateway settings, bound from {@code smartbill.gateway.*}. */
@ConfigurationProperties(prefix = "smartbill.gateway")
public class SmartBillGatewayProperties {

    /** Paths reachable without a token, for any HTTP method (Ant-style patterns). */
    private List<String> publicPaths = new ArrayList<>();

    /** Paths reachable without a token for GET only, such as the public plan catalogue. */
    private List<String> publicGetPaths = new ArrayList<>();

    /**
     * Identity headers a client must never be able to set. They are removed before the request is
     * proxied, so downstream services only ever trust the verified JWT.
     */
    private List<String> stripRequestHeaders = new ArrayList<>(
            List.of("X-Tenant-Id", "X-User-Id", "X-User-Roles", "X-User-Permissions", "X-Authenticated-User"));

    /** Largest accepted request body. */
    private DataSize maxRequestSize = DataSize.ofMegabytes(10);

    private final Cors cors = new Cors();

    public List<String> getPublicPaths() {
        return publicPaths;
    }

    public void setPublicPaths(List<String> publicPaths) {
        this.publicPaths = publicPaths;
    }

    public List<String> getPublicGetPaths() {
        return publicGetPaths;
    }

    public void setPublicGetPaths(List<String> publicGetPaths) {
        this.publicGetPaths = publicGetPaths;
    }

    public List<String> getStripRequestHeaders() {
        return stripRequestHeaders;
    }

    public void setStripRequestHeaders(List<String> stripRequestHeaders) {
        this.stripRequestHeaders = stripRequestHeaders;
    }

    public DataSize getMaxRequestSize() {
        return maxRequestSize;
    }

    public void setMaxRequestSize(DataSize maxRequestSize) {
        this.maxRequestSize = maxRequestSize;
    }

    public Cors getCors() {
        return cors;
    }

    public static class Cors {

        /** Exact origins allowed to call the API from a browser. */
        private List<String> allowedOrigins = new ArrayList<>(List.of("http://localhost:4200"));
        private List<String> allowedMethods = new ArrayList<>(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        private List<String> allowedHeaders = new ArrayList<>(List.of("Authorization", "Content-Type", "Accept",
                "X-Shop-Id", "X-Correlation-Id", "X-Requested-With", "Idempotency-Key"));
        private List<String> exposedHeaders = new ArrayList<>(List.of("X-Correlation-Id", "X-RateLimit-Remaining",
                "X-RateLimit-Replenish-Rate", "X-RateLimit-Burst-Capacity", "Content-Disposition"));
        /** The SPA sends bearer tokens, not cookies, so credentials stay off by default. */
        private boolean allowCredentials = false;
        private Duration maxAge = Duration.ofHours(1);

        public List<String> getAllowedOrigins() {
            return allowedOrigins;
        }

        public void setAllowedOrigins(List<String> allowedOrigins) {
            this.allowedOrigins = allowedOrigins;
        }

        public List<String> getAllowedMethods() {
            return allowedMethods;
        }

        public void setAllowedMethods(List<String> allowedMethods) {
            this.allowedMethods = allowedMethods;
        }

        public List<String> getAllowedHeaders() {
            return allowedHeaders;
        }

        public void setAllowedHeaders(List<String> allowedHeaders) {
            this.allowedHeaders = allowedHeaders;
        }

        public List<String> getExposedHeaders() {
            return exposedHeaders;
        }

        public void setExposedHeaders(List<String> exposedHeaders) {
            this.exposedHeaders = exposedHeaders;
        }

        public boolean isAllowCredentials() {
            return allowCredentials;
        }

        public void setAllowCredentials(boolean allowCredentials) {
            this.allowCredentials = allowCredentials;
        }

        public Duration getMaxAge() {
            return maxAge;
        }

        public void setMaxAge(Duration maxAge) {
            this.maxAge = maxAge;
        }
    }
}
