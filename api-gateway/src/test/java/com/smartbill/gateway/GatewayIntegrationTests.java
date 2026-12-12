package com.smartbill.gateway;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cloud.gateway.filter.ratelimit.RateLimiter;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "eureka.client.enabled=false",
        "spring.cloud.config.enabled=false",
        "EUREKA_USERNAME=unused",
        "EUREKA_PASSWORD=unused",
        "management.health.redis.enabled=false",
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=" + TestBackends.ISSUER,
        "spring.cloud.gateway.server.webflux.httpclient.response-timeout=1500ms",
        "smartbill.gateway.max-request-size=1KB",
        "smartbill.gateway.cors.allowed-origins=http://localhost:4200"
})
class GatewayIntegrationTests {

    private static final DisposableServer AUTH = TestBackends.start("auth-service");
    private static final DisposableServer PRODUCT = TestBackends.start("product-service");
    private static final DisposableServer BILLING = TestBackends.start("billing-service");
    private static final DisposableServer PAYMENT = TestBackends.start("payment-service");

    private static final List<String> BUSINESS_SERVICES = List.of("auth-service", "tenant-service", "user-service",
            "product-service", "inventory-service", "billing-service", "customer-service", "supplier-service",
            "purchase-service", "payment-service", "expense-service", "report-service", "subscription-service",
            "notification-service", "audit-service");

    @DynamicPropertySource
    static void backends(DynamicPropertyRegistry registry) {
        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                () -> "http://127.0.0.1:" + AUTH.port() + "/oauth2/jwks");
        registry.add("spring.cloud.discovery.client.simple.instances.auth-service[0].uri",
                () -> "http://127.0.0.1:" + AUTH.port());
        registry.add("spring.cloud.discovery.client.simple.instances.product-service[0].uri",
                () -> "http://127.0.0.1:" + PRODUCT.port());
        registry.add("spring.cloud.discovery.client.simple.instances.billing-service[0].uri",
                () -> "http://127.0.0.1:" + BILLING.port());
        registry.add("spring.cloud.discovery.client.simple.instances.payment-service[0].uri",
                () -> "http://127.0.0.1:" + PAYMENT.port());
    }

    @AfterAll
    static void stopBackends() {
        AUTH.disposeNow();
        PRODUCT.disposeNow();
        BILLING.disposeNow();
        PAYMENT.disposeNow();
    }

    /** Denies one specific user so the 429 path can be tested without Redis. */
    @TestConfiguration
    static class TestRateLimiterConfig {

        @Bean
        @Primary
        RateLimiter<Object> denyListRateLimiter() {
            return new RateLimiter<>() {
                @Override
                public Mono<Response> isAllowed(String routeId, String id) {
                    boolean allowed = !"user:rate-limited-user".equals(id);
                    return Mono.just(new Response(allowed, Map.of("X-RateLimit-Remaining", allowed ? "9" : "0")));
                }

                @Override
                public Map<String, Object> getConfig() {
                    return Map.of();
                }

                @Override
                public Class<Object> getConfigClass() {
                    return Object.class;
                }

                @Override
                public Object newConfig() {
                    return new Object();
                }
            };
        }
    }

    @LocalServerPort
    private int port;

    /** Real HTTP over the loopback interface, so Host/Origin handling matches production. */
    private WebTestClient client;

    @BeforeEach
    void connect() {
        client = WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(20))
                .build();
    }

    @Autowired
    private RouteLocator routeLocator;

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    // ---- routing -------------------------------------------------------------------------------

    @Test
    void definesOneLoadBalancedRoutePerBusinessServicePlusWebhookRoutes() {
        List<Route> routes = routeLocator.getRoutes().collectList().block();
        assertThat(routes).extracting(Route::getId).containsAll(BUSINESS_SERVICES)
                .contains("payment-webhooks", "notification-webhooks").hasSize(BUSINESS_SERVICES.size() + 2);
        assertThat(routes).allSatisfy(route -> assertThat(route.getUri().getScheme()).isEqualTo("lb"));
        assertThat(routes).filteredOn(route -> BUSINESS_SERVICES.contains(route.getId()))
                .allSatisfy(route -> assertThat(route.getUri().getHost()).isEqualTo(route.getId()));
    }

    @Test
    void settingsKeysAreRoutedToTheServiceThatOwnsThem() {
        client.get().uri("/api/v1/settings/payment")
                .header(HttpHeaders.AUTHORIZATION, bearer(TestBackends.token("user-1")))
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.service").isEqualTo("payment-service");
        client.get().uri("/api/v1/settings/everything")
                .header(HttpHeaders.AUTHORIZATION, bearer(TestBackends.token("user-1")))
                .exchange()
                .expectStatus().isNotFound()
                .expectBody().jsonPath("$.errorCode").isEqualTo("ROUTE_NOT_FOUND");
    }

    @Test
    void internalApisAreNeverReachableThroughTheGateway() {
        for (String path : List.of("/internal/v1/tenants", "/internal/v1/auth/accounts", "/internal/v1/shops/1")) {
            client.post().uri(path)
                    .header(HttpHeaders.AUTHORIZATION, bearer(TestBackends.token("user-1")))
                    .contentType(MediaType.APPLICATION_JSON).bodyValue("{}")
                    .exchange()
                    .expectStatus().isForbidden();
        }
    }

    @Test
    void providerWebhooksNeedNoJwtAndReachTheirService() {
        client.post().uri("/webhooks/v1/payments/razorpay")
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"event\":\"payment.captured\"}")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.service").isEqualTo("payment-service")
                .jsonPath("$.path").isEqualTo("/webhooks/v1/payments/razorpay");
    }

    @Test
    void routesAuthenticatedRequestToTheOwningService() {
        client.get().uri("/api/v1/products?page=0&size=20")
                .header(HttpHeaders.AUTHORIZATION, bearer(TestBackends.token("user-1")))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.service").isEqualTo("product-service")
                .jsonPath("$.path").isEqualTo("/api/v1/products")
                .jsonPath("$.hasAuthorization").isEqualTo(true);

        client.post().uri("/api/v1/invoices/inv-1/cancel")
                .header(HttpHeaders.AUTHORIZATION, bearer(TestBackends.token("user-1")))
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.service").isEqualTo("billing-service");
    }

    @Test
    void publicAuthEndpointsNeedNoToken() {
        client.post().uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"username\":\"owner\",\"password\":\"irrelevant-for-routing\"}")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.service").isEqualTo("auth-service");
    }

    @Test
    void unknownPathIs404Json() {
        client.get().uri("/api/v1/does-not-exist")
                .header(HttpHeaders.AUTHORIZATION, bearer(TestBackends.token("user-1")))
                .exchange()
                .expectStatus().isNotFound()
                .expectHeader().contentType(MediaType.APPLICATION_JSON)
                .expectBody().jsonPath("$.errorCode").isEqualTo("ROUTE_NOT_FOUND");
    }

    @Test
    void serviceWithoutInstancesIs503Json() {
        client.get().uri("/api/v1/customers")
                .header(HttpHeaders.AUTHORIZATION, bearer(TestBackends.token("user-1")))
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectBody()
                .jsonPath("$.success").isEqualTo(false)
                .jsonPath("$.errorCode").isEqualTo("SERVICE_UNAVAILABLE")
                .jsonPath("$.requestId").exists();
    }

    @Test
    void slowUpstreamTimesOutWith504Json() {
        client.get().uri("/api/v1/invoices/slow")
                .header(HttpHeaders.AUTHORIZATION, bearer(TestBackends.token("user-1")))
                .exchange()
                .expectStatus().isEqualTo(504)
                .expectBody().jsonPath("$.errorCode").isEqualTo("GATEWAY_TIMEOUT");
    }

    // ---- authentication ------------------------------------------------------------------------

    @Test
    void missingTokenIsRejectedWith401Json() {
        client.get().uri("/api/v1/products")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .expectHeader().exists("X-Request-Id")
                .expectBody()
                .jsonPath("$.success").isEqualTo(false)
                .jsonPath("$.errorCode").isEqualTo("UNAUTHORIZED");
    }

    @Test
    void tokenSignedWithUnknownKeyIsRejected() {
        String forged = TestBackends.token("user-1", TestBackends.ISSUER, Instant.now().plusSeconds(600),
                TestBackends.FOREIGN_KEY);
        client.get().uri("/api/v1/products")
                .header(HttpHeaders.AUTHORIZATION, bearer(forged))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.errorCode").isEqualTo("INVALID_TOKEN");
    }

    @Test
    void expiredTokenIsRejected() {
        String expired = TestBackends.token("user-1", TestBackends.ISSUER, Instant.now().minusSeconds(3600),
                TestBackends.SIGNING_KEY);
        client.get().uri("/api/v1/products")
                .header(HttpHeaders.AUTHORIZATION, bearer(expired))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.errorCode").isEqualTo("INVALID_TOKEN");
    }

    @Test
    void tokenFromAnotherIssuerIsRejected() {
        String otherIssuer = TestBackends.token("user-1", "https://evil.example", Instant.now().plusSeconds(600),
                TestBackends.SIGNING_KEY);
        client.get().uri("/api/v1/products")
                .header(HttpHeaders.AUTHORIZATION, bearer(otherIssuer))
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void malformedTokenIsRejected() {
        client.get().uri("/api/v1/products")
                .header(HttpHeaders.AUTHORIZATION, "Bearer not.a.jwt")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.errorCode").isEqualTo("INVALID_TOKEN");
    }

    @Test
    void healthIsPublic() {
        client.get().uri("/actuator/health").exchange().expectStatus().isOk();
    }

    // ---- headers -------------------------------------------------------------------------------

    @Test
    void spoofedIdentityHeadersAreStrippedButShopHeaderIsKept() {
        client.get().uri("/api/v1/products")
                .header(HttpHeaders.AUTHORIZATION, bearer(TestBackends.token("user-1")))
                .header("X-Tenant-Id", "tenant-of-someone-else")
                .header("X-User-Id", "admin")
                .header("X-Shop-Id", "shop-1")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.tenantHeader").doesNotExist()
                .jsonPath("$.userHeader").doesNotExist()
                .jsonPath("$.shopHeader").isEqualTo("shop-1");
    }

    @Test
    void validCorrelationIdIsPropagatedDownstreamAndEchoed() {
        client.get().uri("/api/v1/products")
                .header(HttpHeaders.AUTHORIZATION, bearer(TestBackends.token("user-1")))
                .header("X-Request-Id", "trace-abc-12345")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("X-Request-Id", "trace-abc-12345")
                .expectBody().jsonPath("$.requestId").isEqualTo("trace-abc-12345");
    }

    @Test
    void missingOrUnsafeCorrelationIdIsReplacedWithGeneratedOne() {
        WebTestClient.ResponseSpec response = client.get().uri("/api/v1/products")
                .header(HttpHeaders.AUTHORIZATION, bearer(TestBackends.token("user-1")))
                .header("X-Request-Id", "<script>alert(1)</script>")
                .exchange()
                .expectStatus().isOk();
        String generated = response.returnResult(String.class).getResponseHeaders().getFirst("X-Request-Id");
        assertThat(generated).matches("[0-9a-f-]{36}");
        assertThat(response.returnResult(String.class).getResponseHeaders().get("X-Request-Id")).hasSize(1);

        client.get().uri("/api/v1/products")
                .header(HttpHeaders.AUTHORIZATION, bearer(TestBackends.token("user-1")))
                .exchange()
                .expectHeader().valueMatches("X-Request-Id", "[0-9a-f-]{36}");
    }

    // ---- CORS ----------------------------------------------------------------------------------

    @Test
    void preflightFromAllowedOriginSucceeds() {
        client.options().uri("/api/v1/products")
                .header(HttpHeaders.ORIGIN, "http://localhost:4200")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PATCH")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization,content-type,x-shop-id")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:4200")
                .expectHeader().value(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, methods -> assertThat(methods).contains("PATCH"));
    }

    @Test
    void preflightFromUnknownOriginIsRejected() {
        client.options().uri("/api/v1/products")
                .header(HttpHeaders.ORIGIN, "https://evil.example")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .exchange()
                .expectStatus().isForbidden()
                .expectHeader().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
    }

    @Test
    void actualCorsRequestExposesCorrelationHeader() {
        client.get().uri("/api/v1/products")
                .header(HttpHeaders.ORIGIN, "http://localhost:4200")
                .header(HttpHeaders.AUTHORIZATION, bearer(TestBackends.token("user-1")))
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:4200")
                .expectHeader().value(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS,
                        exposed -> assertThat(exposed).contains("X-Request-Id"));
    }

    // ---- limits --------------------------------------------------------------------------------

    @Test
    void oversizedBodyIsRejectedWith413Json() {
        client.post().uri("/api/v1/products")
                .header(HttpHeaders.AUTHORIZATION, bearer(TestBackends.token("user-1")))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"name\":\"" + "x".repeat(2048) + "\"}")
                .exchange()
                .expectStatus().isEqualTo(413)
                .expectBody().jsonPath("$.errorCode").isEqualTo("PAYLOAD_TOO_LARGE");
    }

    @Test
    void rateLimitedUserGets429() {
        client.get().uri("/api/v1/products")
                .header(HttpHeaders.AUTHORIZATION, bearer(TestBackends.token("rate-limited-user")))
                .exchange()
                .expectStatus().isEqualTo(429)
                .expectHeader().valueEquals("X-RateLimit-Remaining", "0");

        client.get().uri("/api/v1/products")
                .header(HttpHeaders.AUTHORIZATION, bearer(TestBackends.token("normal-user")))
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("X-RateLimit-Remaining", "9");
    }

    @Test
    void methodNotRoutedForUnknownVerbStillReturnsJson() {
        client.method(HttpMethod.GET).uri("/not-an-api-path")
                .header(HttpHeaders.AUTHORIZATION, bearer(TestBackends.token("user-1")))
                .exchange()
                .expectStatus().isNotFound()
                .expectBody().jsonPath("$.success").isEqualTo(false);
    }
}
