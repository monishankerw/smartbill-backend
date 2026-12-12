# api-gateway

Reactive Spring Cloud Gateway (`spring-cloud-starter-gateway-server-webflux`) on port **8080**. It is
the only public entry point.

## Routes (`lb://` through Eureka)

Routes follow the catalog in [`API_CONTRACT.md`](../API_CONTRACT.md):

| Service | Paths |
|---|---|
| auth-service | `/api/v1/auth/**` |
| tenant-service | `/api/v1/tenants/**`, `/api/v1/shops/**`, `/api/v1/settings/business`, `/settings/invoice`, `/settings/tax` |
| user-service | `/api/v1/users/**`, `/api/v1/roles/**`, `/api/v1/permissions/**` |
| product-service | `/api/v1/products/**`, `/categories/**`, `/brands/**`, `/units/**` |
| inventory-service | `/api/v1/inventory/**` |
| billing-service | `/api/v1/invoices/**`, `/sales-returns/**`, `/credit-notes/**` |
| customer-service | `/api/v1/customers/**` |
| supplier-service | `/api/v1/suppliers/**` |
| purchase-service | `/api/v1/purchase-orders/**`, `/purchases/**`, `/purchase-returns/**` |
| payment-service | `/api/v1/payments/**`, `/api/v1/refunds/**`, `/api/v1/settings/payment` |
| expense-service | `/api/v1/expenses/**`, `/expense-categories/**` |
| report-service | `/api/v1/dashboard/**`, `/api/v1/reports/**` (30 s timeout) |
| subscription-service | `/api/v1/subscriptions/**` (`GET /plans` is public) |
| notification-service | `/api/v1/notifications/**`, `/api/v1/settings/notifications` |
| audit-service | `/api/v1/audit/**` |
| payment-webhooks → payment-service | `/webhooks/v1/payments/**`, `/refunds/**`, `/settlements/**` (public, no JWT; the service verifies signatures) |
| notification-webhooks → notification-service | `/webhooks/v1/notifications/**` (public, no JWT) |

`/internal/**` is **denied** at the gateway. `/oauth2/**` and `/.well-known/**` are not routed; they
stay on the private network. Other settings keys are not routed (404).

## Edge behaviour

| Concern | Implementation |
|---|---|
| Authentication | OAuth2 resource server. RS256 JWTs are verified against `JWT_JWK_SET_URI`, with issuer (`JWT_ISSUER_URI`) and expiry checks |
| Public paths | `smartbill.gateway.public-paths`: login, register, refresh, logout, forgot-password, verify-otp, reset-password, accept-invitation and `/webhooks/v1/**`. `public-get-paths`: `/api/v1/subscriptions/plans/**`. Health and info are always open |
| Identity spoofing | `HeaderSanitizingGlobalFilter` removes `X-Tenant-Id`, `X-User-Id`, `X-User-Roles` and similar headers. `X-Shop-Id` passes through and services check it against the JWT |
| CORS | Spring Security CORS from `smartbill.gateway.cors.*`. Origins come from `CORS_ALLOWED_ORIGINS`; no credentials, because bearer tokens are used |
| Rate limiting | `RequestRateLimiter` with Redis token buckets, keyed by JWT subject, or by client IP when there is no token |
| Correlation ID | `CorrelationIdWebFilter` accepts a safe `X-Request-Id` (8–64 characters from `[A-Za-z0-9._-]`) or generates a UUID, forwards it downstream and echoes it on every response, errors included |
| Request logging | `com.smartbill.gateway.access` logs one line per request: method, path without the query string, status, latency, route, client IP and correlation ID |
| Size limit | `RequestSizeLimitWebFilter` returns 413 above `GATEWAY_MAX_REQUEST_SIZE` (default 10MB), whether the body has a declared length or is chunked |
| Timeouts | connect 2 s, response `GATEWAY_RESPONSE_TIMEOUT` (default 10 s), report routes 30 s |
| Retries | GET only, 2 retries, only for connection failures, 502 and 503 |
| Errors | `GatewayErrorWebExceptionHandler` returns the `ApiResponse` JSON for 404, 413, 503, 504 and 500. 401 and 403 come from JSON entry points |

The gateway imports the config server optionally (`optional:configserver:`), so it also runs standalone.

## Known limits

- The 429 response from `RequestRateLimiter` has an empty body (a Spring Cloud Gateway behaviour) but
  keeps the correlation and rate-limit headers.
- If Redis is down the rate limiter lets requests through (fail-open). This is the Spring Cloud Gateway default.
- Behind a load balancer, set `FORWARD_HEADERS_STRATEGY=framework` so the client IP comes from `X-Forwarded-For`.

## Tests

`GatewayIntegrationTests` (24 tests) starts the gateway on a random port, with fake downstream
services and a JWKS served by Reactor Netty, and signs real RS256 tokens. It covers:

- routing and the route table;
- 401 for a missing, forged, expired, wrong-issuer or malformed token;
- stripping of spoofed headers;
- correlation-ID propagation;
- CORS preflight, allowed and denied;
- 404, 503, 504 and 413 responses as JSON;
- 429 rate limiting, using a stub limiter so Redis is not needed;
- settings-key routing, the `/internal/**` deny rule, and public webhook routing.

`RateLimitKeyResolverTest` covers the rate-limit key.
