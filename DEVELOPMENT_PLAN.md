# SmartBill Backend: Development Plan

We work one phase at a time. A phase is marked done only once its build and tests have actually run.
Phases 3–15 below are the proposed breakdown of the remaining specification; reorder them if the
product specification says otherwise.

| # | Phase | Status |
|---|---|---|
| 1 | Parent Maven project + `common-library` | ✅ Done (2026-12-12) |
| 2 | Infrastructure: `discovery-server`, `config-server`, `api-gateway`, docker-compose | ✅ Done (2026-12-12); Docker parts not run, see below |
| 3 | Auth, Tenant and User services (Spring Authorization Server, RSA JWKS, tenants and shops, users, roles, permissions) | ⏭ Next |
| 4 | Product service (catalogue, categories, brands, units, HSN/GST rates, barcodes) | Planned |
| 5 | Inventory service (stock per shop, movements, adjustments, transfers, low-stock alerts) | Planned |
| 6 | Customer and Supplier services (profiles, credit ledgers, payments against dues) | Planned |
| 7 | Kafka event backbone: transactional outbox, idempotent consumers, retry and dead-letter topics, event schemas | Planned |
| 8 | Billing service (invoices, GST/CGST/SGST/IGST, sales returns, credit notes) + Saga orchestration billing ↔ inventory ↔ payment | Planned |
| 9 | Payment service (payments, refunds, reconciliation; gateway integration in test mode only) | Planned |
| 10 | Purchase service (purchases, purchase returns, supplier payments; stock-in via events) | Planned |
| 11 | Expense and Report services (expenses; read-model projections, dashboards, GST reports, exports) | Planned |
| 12 | Subscription and Notification services (plans, limits, renewals; SMS, e-mail, WhatsApp via provider abstractions) | Planned |
| 13 | Audit service + observability (audit trail from events, tracing, metrics, central logs) | Planned |
| 14 | Hardening: Testcontainers integration suites, contract tests, end-to-end tests through the gateway, security review, performance | Planned |
| 15 | Delivery: Kubernetes manifests, GitHub Actions CD, AWS deployment plan (EKS, RDS, MSK, ElastiCache). Plan only: nothing paid is provisioned without explicit approval | Planned |

---

## Phase 1: Parent project + common-library ✅

**Versions** (checked on Maven Central and Docker Hub on 2026-12-12; nothing guessed):

- Spring Boot 3.5.16, the latest 3.5.x;
- Spring Cloud 2025.0.3, the latest 2025.0.x;
- Maven wrapper 3.9.16;
- maven-enforcer 3.7.0, requiring Java ≥ 21 and Maven ≥ 3.9;
- bytecode target Java 21.

**Delivered** (`common-library`): `BaseEntity`, `TenantEntity` (with a Hibernate tenant filter),
`ApiResponse`, `PaginatedResponse`, `FieldErrorDetail`, `ErrorCode`, `SmartBillException`,
`ResourceNotFoundException`, `BusinessException`, `ValidationException`,
`DuplicateResourceException`, `UnauthorizedException` and `ForbiddenException`. Also
`GlobalExceptionHandler`, `CorrelationIdUtils` and `CorrelationIdFilter`, `TenantContext` and
`TenantPrincipal`, `JwtTenantClaimsExtractor` and `TenantContextFilter`, `SmartBillRole`,
`MoneyUtils`, `DateTimeUtils`, `PageResponses`, and Spring Boot auto-configuration for servlet
services. It contains no business entities.

## Phase 2: Infrastructure ✅

- **discovery-server** (8761): Eureka behind HTTP Basic, with public health checks.
- **config-server** (8888): native backend; a shared `application.yml` plus one file for each of
  the 15 services and the gateway. Secrets stay as placeholders.
- **api-gateway** (8080):
  - 15 `lb://` routes;
  - JWT validation against a JWKS URI, with issuer and expiry checks;
  - public and protected paths, CORS, Redis rate limiting;
  - correlation ID, access log, 413 size limit, timeouts, safe retries;
  - JSON error handler and stripping of spoofed identity headers.
- **docker-compose.yml**: MySQL 8.4.13 (one database and one user per service, created by
  `docker/mysql/init/01-create-service-databases.sh` from `<SERVICE>_DB_PASSWORD` variables),
  Redis 8.12.2, Kafka 4.3.2 (KRaft), and the three infrastructure services. Infrastructure ports are
  bound to 127.0.0.1.
- Each Spring module has a multi-stage `Dockerfile` (Temurin 21 Alpine, layered jar, non-root user,
  health check) and a `README.md`. The repository also has `.env.example` (no real credentials) and
  a GitHub Actions CI workflow (`./mvnw -B verify` on JDK 21).

## Verification record

Command: `./mvnw -B clean verify` from the repository root, run on 2026-12-12.

| Run | JDK | Result |
|---|---|---|
| 1 | OpenJDK 27 (Homebrew), Maven 3.9.16 (wrapper) | BUILD SUCCESS, 40.2 s |
| 2 | Temurin 24.0.2, Maven 3.9.16 (wrapper) | BUILD SUCCESS, 24.7 s |

Test totals were identical in both runs:

```
common-library    Tests run: 52, Failures: 0, Errors: 0, Skipped: 0
discovery-server  Tests run: 2,  Failures: 0, Errors: 0, Skipped: 0
config-server     Tests run: 19, Failures: 0, Errors: 0, Skipped: 0
api-gateway       Tests run: 23, Failures: 0, Errors: 0, Skipped: 0
Total             96 tests, 0 failures
```

Problems found and fixed while getting to green:

1. A JPA test expected the cross-tenant error wrapped in another exception, but Hibernate throws it
   directly. The test was wrong; the behaviour was correct.
2. `DedupeResponseHeader` ran after `RequestRateLimiter` had already committed a 429, which caused an
   `UnsupportedOperationException`. The default filters were reordered.
3. Gateway CORS tests used the in-process `WebTestClient`, which sends requests without a host, so
   CORS rejected them as "malformed origin". The tests now send real HTTP to the random port.

**Not verified (environment limits):**

- **Docker is not installed on this machine.** The `docker compose` stack, the Dockerfiles and the
  MySQL init script inside a real MySQL container have **not** been built or run. The YAML files
  parse, and the init script was dry-run with a stub `mysql` client: it generated all 15
  databases, users and grants, and refused a missing password or one containing a quote.
- **No JDK 21 is installed locally.** The code compiles with `--release 21`. CI runs on JDK 21.

## Decisions and notes for the frontend (`../smartbill-ui`)

- Set the frontend API base URL to `http://localhost:8080/api/v1` (it is currently
  `http://localhost:8080/api`).
- Responses are wrapped in `ApiResponse<T>`, so `Api` in `src/app/core/services/api.ts` needs to
  read `.data`. Inside it, the page shape (`items,total,page,size`, zero-based) is unchanged.
- The frontend's `X-Shop-Id` header is honoured only for shops listed in the JWT `shop_ids` claim.
- CORS allows `http://localhost:4200` by default (`CORS_ALLOWED_ORIGINS`).

## What Phase 3 needs

1. **auth-service (8081)**
   - Spring Authorization Server with an RSA key pair. The key comes from a mounted keystore or a
     secret, never from the repository; plan for key rotation (`kid`).
   - JWKS at `/oauth2/jwks`; issuer equal to `JWT_ISSUER_URI`.
   - Access tokens carry `sub`, `tenant_id`, `roles`, `permissions` and `shop_ids`, as
     `JwtTenantClaimsExtractor` expects.
   - Endpoints `/api/v1/auth/login|register|refresh|forgot-password|reset-password|verify-otp|change-password`,
     with refresh-token rotation, BCrypt or Argon2 password hashing, and lockout or throttling.
   - Flyway schema in `smartbill_auth`.
2. **tenant-service (8082)**
   - Tenants, shops (GSTIN, address, state code for IGST vs CGST/SGST), and `/api/v1/settings/{key}`.
   - Shop membership feeds the `shop_ids` claim, through auth-service calling it over OpenFeign
     with Resilience4j, or through a replicated read model.
3. **user-service (8083)**: users per tenant, roles (`SmartBillRole`), permissions, and shop
   assignments.
4. **Shared per-service setup**
   - `spring-boot-starter-oauth2-resource-server`, plus `common-library`, which registers the
     tenant filter.
   - Enable `TenantEntity.TENANT_FILTER` per request: an aspect or interceptor on the Hibernate
     `Session`.
   - `spring.config.import: optional:configserver:` and a Eureka client.
   - Testcontainers MySQL for repository tests. This needs Docker.
5. **Gateway**: once auth-service exists, point `JWT_JWK_SET_URI` at it and check a real
   login → token → protected route flow end to end.
6. **Infrastructure**: install Docker so the compose stack can be verified (still open from Phase 2).
