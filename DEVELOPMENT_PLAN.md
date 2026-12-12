# SmartBill Backend: Development Plan

We work one phase at a time. A phase is marked done only once its build and tests have actually run.
**API contract:** [`API_CONTRACT.md`](API_CONTRACT.md), generated from the user's catalog
(`docs/api-catalog.md`), is binding. Endpoint names and HTTP methods match it exactly. Each phase
marks its endpoints implemented in `scripts/api_contract.py` and adds a `CatalogContractTest`.

Phase numbers follow the product prompts: prompt 1 was split into Phases 1 and 2, the business
prompts follow in order, and prompt 17 (the development loop) is how this plan is executed rather
than a phase of its own.

| # | Phase (prompt) | Status |
|---|---|---|
| 1 | Parent Maven project + `common-library` | ✅ Done (2026-12-12) |
| 2 | Infrastructure: `discovery-server`, `config-server`, `api-gateway`, docker-compose | ✅ Done (2026-12-12); Docker parts not run |
| 3 | Auth Service: Spring Authorization Server, registration, login, password hashing, RSA JWT, JWKS, refresh rotation, logout, forgot password, rate limiting, Flyway, Postman | ✅ Done (2026-12-12); MySQL and Kafka paths not run locally |
| 4 | Tenant Service + User Service: business registration, shops and branches, owners, managers, cashiers, accountants, role permissions, tenant isolation, shop access, onboarding | ✅ Done (2026-12-12); MySQL not run locally |
| 5 | Product Service: CRUD, categories, brands, units, SKU, barcode, HSN, GST rates, prices, search, CSV import, Kafka outbox | ✅ Done (2026-12-12); MySQL not run locally |
| 6 | Inventory Service: shop-wise stock, in, out, adjust, transfer, history, low-stock alerts, reservations (commit and release), locking, idempotency, consumers, outbox, concurrency tests | ✅ Done (2026-12-12); MySQL not run locally |
| 7 | Billing and POS Service: invoices, GST CGST/SGST/IGST, discounts, numbering, PDF, sales returns, credit notes, price snapshots, reservation + payment Saga | ⏭ Next |
| 8 | Payment Service: cash, UPI, card, bank, credit; provider adapter, webhooks with signature checks, idempotency, status inquiry, refunds, settlement, reconciliation, mock provider | Planned |
| 9 | Saga orchestration Billing ↔ Inventory ↔ Payment: persistent saga state, outbox, idempotent consumers, compensation, retry, dead-letter topics, timeout reconciliation, failure tests | Planned |
| 10 | Customer Service + Supplier Service: CRUD, search, purchase history, ledgers, outstanding balances | Planned |
| 11 | Purchase Service + Expense Service: POs, goods received, returns, stock via events, supplier payments, expense categories, GST info | Planned |
| 12 | Report Service: Kafka read models, dashboard, sales, P&L, GST, stock and payment reports, CSV and PDF export, deduplication | Planned |
| 13 | Subscription, Notification and Audit services: plans, entitlements, trials, renewals, e-mail, SMS and WhatsApp adapters, low-stock alerts, immutable audit | Planned |
| 14 | Angular frontend aligned with the backend contracts (the existing `../smartbill-ui` uses a mock API) | Planned |
| 15 | Testing and security review across the codebase | Planned |
| 16 | Docker and AWS deployment: ECS Fargate, ECR, RDS, S3, CloudFront, Secrets Manager, CloudWatch; pilot and production options. Plan only: nothing paid is provisioned without explicit approval | Planned |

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

## Phase 3: Auth Service ✅

Delivered `auth-service` (8081):

- **Spring Authorization Server 1.5.8** serves the JWKS, the server metadata and
  `client_credentials` tokens for internal services. User sessions come from the REST API.
- **Endpoints:** register, login, refresh with rotation and reuse detection, logout, logout-all,
  forgot-password (OTP), verify-otp (single-use reset token), reset-password, change-password, `me`.
- **Credentials and limits:** BCrypt through a delegating encoder; lockout after 5 failures; Redis
  fixed-window rate limits.
- **Keys:** RSA signing keys from PEM files (`scripts/generate-jwt-keys.sh`), with rotation support.
- **Persistence and events:** Flyway V1 and V2; events written through the outbox; a scheduled
  clean-up job.
- **Delivery:** Postman collection, Dockerfile, compose service, README.

Changes to Phase 1 code made for this phase:

- `BaseEntity` IDs are now **UUIDv7 strings (CHAR(36))** instead of `BIGINT` identity. No service
  had used it yet. The frontend expects string IDs, and IDs must be shared across services and
  events.
- Added to common-library:
  - the transactional outbox (publisher, relay, Kafka sender, DDL);
  - `IdGenerator`;
  - `SmartBillJwtAuthenticationConverter` and `JsonSecurityErrorHandlers`;
  - error codes `INVALID_CREDENTIALS`, `ACCOUNT_LOCKED` and `ACCOUNT_DISABLED`.
- Gateway: `/api/v1/auth/logout` is public, because it is authenticated by the refresh token.
- Dockerfiles copy the whole reactor (`COPY . .`, filtered by `.dockerignore`), so new modules need
  no Dockerfile edits.

## Phase 4: Tenant Service + User Service ✅

- **tenant-service (8082):**
  - Onboarding from `auth.user-registered`: the tenant plus a primary shop.
  - Shops and branches with GST state codes, primary switching and soft deactivation.
  - `/settings/{key}` with typed validation for the five sections of the client's `AppSettings`.
  - An onboarding checklist and completion, and a platform tenant list for SUPER_ADMIN.
- **user-service (8083):**
  - Staff invitations, role and shop assignment with owner and manager rules, activation and
    deactivation, self-service profile and a role catalogue.
  - A shop read model fed by events. Owners automatically get every shop.
- **auth-service:**
  - Consumes `user.staff-invited` (invited accounts, a 7-day set-password link) and
    `user.access-changed` (roles and shops in future tokens; deactivation revokes sessions).
  - New endpoint `POST /api/v1/auth/accept-invitation`, which the gateway treats as public.
  - Guard rails stop events from granting SUPER_ADMIN or SHOP_OWNER, changing an owner, or crossing
    tenants.
- **Event flow:**
  - `auth.user-registered` → tenant-service (tenant + shop) and user-service (owner);
  - `tenant.shop-*` → user-service (owner access);
  - `user.access-changed` → auth-service (token claims);
  - `user.staff-invited` → auth-service → `auth.invitation-issued` (notifications, Phase 13) and
    `auth.credentials` → user-service.

Changes to earlier code:

- **Tenant isolation now uses Hibernate `@TenantId`** instead of a filter each service had to enable.
  `TenantIdentifierResolver` takes the session tenant from `TenantContext`, so every query, `find`
  and bulk update is tenant-scoped. SUPER_ADMIN without a tenant is root; no context sees nothing.
  Tests prove reads by primary key and bulk updates cannot cross tenants.
- Added to common-library:
  - idempotent consumers (`processed_events`), a Kafka error handler with exponential retry and
    per-service DLT (`<topic>.<app>.DLT`), with malformed or invalid events dead-lettered immediately;
  - `SecurityExceptionAdvice`, so a failed `@PreAuthorize` is a 403 rather than a 500;
  - `RolePermissions`, moved from auth-service;
  - `ContactFormats` and `IndianStates` (GST state codes);
  - `TenantContext.callAs` and `requireShopAccess`; `BaseEntity.assignId` for IDs issued by other
    services.
- auth-service migration V3 adds `password_set`, `auth_invitations` and `processed_events`.
- Compose: tenant-service and user-service. Config server: outbox and messaging enabled per service;
  Kafka listener `ack-mode: record`.

## API catalog adoption (during Phase 4) ✅

The user's catalog lists 226 frontend, 23 internal and 4 webhook endpoints. It is adopted as the
contract.

**Contract files**

- [`API_CONTRACT.md`](API_CONTRACT.md) gives each endpoint's status, access rule and Idempotency-Key
  marker, plus the extensions, deviations and removed endpoints.
- [`postman/SmartBill.postman_collection.json`](postman/SmartBill.postman_collection.json) has 260
  requests: every endpoint, a service-token request, and test scripts that store tokens and IDs.
  Planned requests are labelled.
- Both are generated by `scripts/api_contract.py`.

**Status: 48/226 frontend and 6/23 internal endpoints implemented.** The auth, tenant and user
services cover their sections in full. A `CatalogContractTest` in each service proves every catalog
endpoint is mapped with its exact method and path.

**Common changes**

- The response envelope is now `{success, message, data, errorCode, requestId, timestamp}`. `data` is
  always present (`null` on errors), and `errors` lists field errors.
- The request ID moved from `X-Correlation-Id` to **`X-Request-Id`** everywhere: header, body, MDC and
  event envelopes.
- Internal API rules (`InternalApi`):
  - service tokens only (`token_use=service`, scopes `internal.read` / `internal.write`);
  - the tenant comes from `X-Tenant-Id`, trusted only on `/internal/**`;
  - service tokens are refused on `/api/**`.

**Auth service**

- Added `send-otp`, `verify-email` and `verify-mobile` (OTP challenges, `auth.otp-requested` event),
  `GET /auth/sessions` (`sid` claim marks the current session) and `DELETE /auth/sessions/{id}`.
- Added internal `POST /internal/v1/auth/accounts` and `/accounts/{id}/revoke-sessions`.
- Custom-role permissions now appear in tokens (`auth_user_permissions`).
- Migration V4.

**Owner shop gap closed.** At registration the auth service chooses the primary shop's ID, grants it
to the owner and announces it as `primaryShopId`. The tenant service creates the shop with that ID,
and the user service gives it to the owner. So the owner's **first** token already carries `shop_ids`
(a test checks this).

**Tenant service**

- Added `GET /tenants/{id}`, `PUT /tenants/me`, `PATCH /tenants/{id}/status`,
  `PUT /shops/{id}`, `PATCH /shops/{id}/status` and `GET /shops/{id}/profile`.
- Settings are now `business`, `invoice` and `tax` only.
- Added internal `POST /internal/v1/tenants`, `GET /internal/v1/tenants/{id}/status` and
  `GET /internal/v1/shops/{id}`.

**User service**

- Added `PUT /users/{id}`, `PATCH /users/{id}/status`, `PUT /users/me`, `/users/{id}/shops` and
  `/users/{id}/roles`.
- **Tenant custom roles:** `POST/PUT/DELETE /roles`, `PUT /roles/{id}/permissions` and
  `GET /permissions`. Owners manage them; managers may assign only roles whose permissions they hold.
- Added internal `POST /internal/v1/users/access/validate`. Migration V2.

**Gateway**

- Routes follow the catalog: `/invoices/**`, `/dashboard/**` + `/reports/**` → report-service,
  `/settings/payment` → payment-service, `/settings/notifications` → notification-service.
- `/internal/**` is **denied**. `/oauth2/**` and `/.well-known/**` are no longer public.
- `/webhooks/v1/**` has dedicated public routes to the payment and notification services, which must
  verify signatures (Phases 8 and 13).

**Docs:** springdoc 2.8.17. OpenAPI is served at `/v3/api-docs` and `/swagger-ui/index.html` on auth,
tenant and user (`API_DOCS_ENABLED=false` in production).

**Deviations kept (see `API_CONTRACT.md`)**

- `reset-password` needs the single-use `resetToken`, for security.
- `send-otp` is for verifying the signed-in user's own contact details.
- Staff are invited without a password.
- The `sort=` parameter is not supported yet on shops and users.

## Phase 5: Product Service ✅

`product-service` (8084) implements all 26 catalog endpoints and internal `POST /internal/v1/products/batch`.

- **Products:**
  - GST-rate set and HSN validation; selling price including tax must not exceed the MRP.
  - `BigDecimal` money with `taxableUnitPrice`.
  - SKU (upper-case, immutable) and barcode unique per tenant.
  - Archive and status changes; search, SKU and barcode lookups; filters and `sort=field,dir`.
- **Categories, brands, units:**
  - a category tree of at most 3 levels, with cycle checks;
  - unique names and codes;
  - archive refused while in use;
  - 10 default units seeded from `tenant.tenant-created` (idempotent consumer).
- **CSV:**
  - import upserts by SKU, with a per-row error report and `dryRun`;
  - export uses the same columns, UTF-8 with BOM, with formula-injection escaping.
- **Images:** PNG, JPEG or WebP checked by file signature, at most 2 MB and 5 per product, on a local
  volume (`ImageStorage`, S3 in Phase 16). Extension `GET …/images/{imageId}`.
- **Events:** `smartbill.product.products` carries created, updated, price-changed and status-changed
  events with a full snapshot.
- **Also changed:**
  - common-library `SortParser`: whitelisted `sort=field,dir`;
  - `API_CONTRACT.md` and Postman regenerated (74/226 frontend, 7/23 internal implemented);
  - compose service with an image volume, Dockerfile and README.
- **Bug found by tests:** Spring splits `sort=createdAt,desc` into two values, so the controller now
  reads the raw `sort` parameters.

## Phase 6: Inventory Service ✅

`inventory-service` (8085) implements all 19 catalog endpoints and the 5 internal endpoints
(`reserve`, `commit`, `release`, `reservations/{id}`, `purchase-stock-in`).

- **Stock ledger:**
  - one locked stock row per shop and product;
  - append-only movements;
  - batches with expiry consumed first-expiry-first-out;
  - weighted average cost;
  - CHECK constraints keep stock non-negative.
- **Operations:** opening stock (once), stock-in, stock-out, adjustments (count or change), damage
  records, transfers (request → dispatch → receive, partial receipt, cancel with stock return), and
  low-stock, history, batch and expiry queries.
- **Reservations** for the billing saga: all-or-nothing, idempotent per `reservationKey`, commit
  (SALE) and release idempotent, TTL plus an expiry job (it runs as platform root to find work, then
  as each tenant).
- **Read models** of products and shops from events; stock and reservation events through the outbox.
- **common-library `IdempotencyService`:** `Idempotency-Key` handling with claim, result stored in the
  same transaction, replay, 422 on a reused key, 409 while in progress. It is required on the six
  stock-changing POSTs.
- **Contract:** regenerated, now 93/226 frontend and 12/23 internal endpoints implemented.
- **Bug found by tests:** the outbox aggregate ID `shopId:productId` exceeded the 64-character column.
  Stock events are now keyed by product ID.

## Verification record

**2026-12-12, after Phase 6.** Ran `./mvnw -B clean verify` (OpenJDK 27, Maven 3.9.16 wrapper):
**BUILD SUCCESS**, 1 min 57 s.

```
common-library     Tests run: 75, Failures: 0, Errors: 0, Skipped: 0
discovery-server   Tests run: 2,  Failures: 0, Errors: 0, Skipped: 0
config-server      Tests run: 19, Failures: 0, Errors: 0, Skipped: 0
api-gateway        Tests run: 26, Failures: 0, Errors: 0, Skipped: 0
auth-service       Tests run: 68, Failures: 0, Errors: 0, Skipped: 1
tenant-service     Tests run: 33, Failures: 0, Errors: 0, Skipped: 0
user-service       Tests run: 31, Failures: 0, Errors: 0, Skipped: 0
product-service    Tests run: 44, Failures: 0, Errors: 0, Skipped: 0
inventory-service  Tests run: 37, Failures: 0, Errors: 0, Skipped: 0
Total              335 tests: 334 passed, 1 skipped (AuthMySqlContainerTest: Docker not installed)
```

The inventory concurrency tests ran against H2's row locks. The same `SELECT … FOR UPDATE` path has
not been run against real MySQL InnoDB locally (no Docker). Also unverified: the Redis rate-limit
store, and the compose stack and images.

**2026-12-12, after Phase 5.** Ran `./mvnw -B clean verify` (OpenJDK 27, Maven 3.9.16 wrapper):
**BUILD SUCCESS**, 1 min 26 s.

```
common-library    Tests run: 71, Failures: 0, Errors: 0, Skipped: 0
discovery-server  Tests run: 2,  Failures: 0, Errors: 0, Skipped: 0
config-server     Tests run: 19, Failures: 0, Errors: 0, Skipped: 0
api-gateway       Tests run: 26, Failures: 0, Errors: 0, Skipped: 0
auth-service      Tests run: 68, Failures: 0, Errors: 0, Skipped: 1
tenant-service    Tests run: 33, Failures: 0, Errors: 0, Skipped: 0
user-service      Tests run: 31, Failures: 0, Errors: 0, Skipped: 0
product-service   Tests run: 44, Failures: 0, Errors: 0, Skipped: 0
Total             294 tests: 293 passed, 1 skipped (AuthMySqlContainerTest: Docker not installed)
```

Not verified locally: MySQL, the Redis rate-limit store, and the compose stack and images (no Docker).

**2026-12-12, after the API catalog adoption.** Ran `./mvnw -B clean verify` (OpenJDK 27, Maven 3.9.16
wrapper): **BUILD SUCCESS**, 1 min 9 s.

```
common-library    Tests run: 69, Failures: 0, Errors: 0, Skipped: 0
discovery-server  Tests run: 2,  Failures: 0, Errors: 0, Skipped: 0
config-server     Tests run: 19, Failures: 0, Errors: 0, Skipped: 0
api-gateway       Tests run: 26, Failures: 0, Errors: 0, Skipped: 0
auth-service      Tests run: 68, Failures: 0, Errors: 0, Skipped: 1
tenant-service    Tests run: 33, Failures: 0, Errors: 0, Skipped: 0
user-service      Tests run: 31, Failures: 0, Errors: 0, Skipped: 0
Total             248 tests: 247 passed, 1 skipped (AuthMySqlContainerTest: Docker not installed)
```

This includes the 57 `CatalogContractTest` cases (auth 17, tenant 21, user 19) and the
embedded-Kafka end-to-end test. Still not verified locally: MySQL (Flyway V1–V4 on real MySQL), the
Redis rate-limit store, and the compose stack and images (Docker is not installed).

**2026-12-12, after Phase 4.** Ran `./mvnw -B clean verify` (OpenJDK 27, Maven 3.9.16 wrapper):
**BUILD SUCCESS**, 1 min 8 s.

```
common-library    Tests run: 68, Failures: 0, Errors: 0, Skipped: 0
discovery-server  Tests run: 2,  Failures: 0, Errors: 0, Skipped: 0
config-server     Tests run: 19, Failures: 0, Errors: 0, Skipped: 0
api-gateway       Tests run: 23, Failures: 0, Errors: 0, Skipped: 0
auth-service      Tests run: 45, Failures: 0, Errors: 0, Skipped: 1
tenant-service    Tests run: 11, Failures: 0, Errors: 0, Skipped: 0
user-service      Tests run: 9,  Failures: 0, Errors: 0, Skipped: 0
Total             177 tests: 176 passed, 1 skipped (AuthMySqlContainerTest: Docker not installed)
```

`TenantKafkaEndToEndTest` ran against a real in-JVM KRaft broker (`@EmbeddedKafka`), so the
outbox → Kafka → consumer → DLT path is verified locally. Not verified locally: MySQL (no
Docker), the Redis rate-limit store, and the compose stack and images.

**2026-12-12, after Phase 3.** Ran `./mvnw -B clean verify` from the repository root (OpenJDK 27,
Maven 3.9.16 wrapper): **BUILD SUCCESS**, 1 min 0 s.

```
common-library    Tests run: 61, Failures: 0, Errors: 0, Skipped: 0
discovery-server  Tests run: 2,  Failures: 0, Errors: 0, Skipped: 0
config-server     Tests run: 19, Failures: 0, Errors: 0, Skipped: 0
api-gateway       Tests run: 23, Failures: 0, Errors: 0, Skipped: 0
auth-service      Tests run: 39, Failures: 0, Errors: 0, Skipped: 1
Total             144 tests: 143 passed, 1 skipped
```

The skipped test is `AuthMySqlContainerTest` (Testcontainers MySQL 8.4), skipped because Docker is
not installed. It runs in CI. Auth tests use H2 in MySQL mode with the real Flyway migrations and
`ddl-auto=validate`. That caught one real mismatch (hash columns `CHAR(64)` mapped as `VARCHAR`),
which is now fixed. **Not verified locally:**

- the migrations and schema validation on real MySQL;
- the outbox relay sending to a real Kafka broker. The relay logic is tested with a fake sender;
- the Redis rate-limit store. The in-memory store was tested;
- the compose stack and the Dockerfiles.

**2026-12-12, after Phase 2:** `./mvnw -B clean verify` ran on OpenJDK 27 (40.2 s) and Temurin
24.0.2 (24.7 s). Both passed: 96 tests, 0 failures (common-library 52, discovery-server 2,
config-server 19, api-gateway 23). Problems fixed along the way:

1. A JPA test expected the cross-tenant error wrapped in another exception (the test was wrong).
2. `DedupeResponseHeader` ran after a committed 429; the default filters were reordered.
3. Gateway CORS tests used the in-process `WebTestClient`, which sends no host; they now use real
   HTTP.

**Environment limits:** Docker is not installed and no JDK 21 is installed on this machine. Code
compiles with `--release 21`, and CI runs JDK 21 with Docker.

## Decisions and notes for the frontend (`../smartbill-ui`)

- **Contract:** follow [`API_CONTRACT.md`](API_CONTRACT.md) (exact catalog paths).
- **API base URL:** set it to `http://localhost:8080/api/v1` (it is currently `http://localhost:8080/api`).
- **Settings:** the web client's single `/settings/{key}` store splits by owner. Use `/settings/business`
  (renamed from `businessProfile`), `/settings/invoice` and `/settings/tax` on the tenant service,
  `/settings/payment` on the payment service and `/settings/notifications` on the notification service.
- **Updates:** use `PUT` instead of `PATCH` for shops and users, and `PATCH …/status` instead of `DELETE`.
- **Response envelope:** responses are wrapped in `ApiResponse<T>`, so `Api` must read `.data`. The
  page shape (`items,total,page,size`, zero-based) is unchanged.
- **Auth session:** register, login and refresh return `{token, tokenType, expiresAt (epoch ms),
  expiresIn, refreshToken, refreshExpiresAt, user}`, which is compatible with the client's
  `AuthSession`. `user` adds `tenantId`, `roles`, `shopIds` and `emailVerified`.
- **Request IDs:** send `X-Request-Id`; errors carry `requestId` and `errorCode`.
- **Staff invitations:** `POST /users` takes no password; invitees receive a link and call
  `POST /auth/accept-invitation {token, password}`. The client's "create user with password" form
  must change. `DELETE /users/{id}` deactivates the user.
- **Shops:** use `isPrimary`, `POST /shops/{id}/primary` and `PATCH /shops/{id}/status` (`INACTIVE` to deactivate).
- **Role names:** the backend roles are `SUPER_ADMIN`, `SHOP_OWNER`, `MANAGER`, `CASHIER`,
  `ACCOUNTANT` and `INVENTORY_MANAGER`. The client's `OWNER`/`ADMIN` must be mapped to these (Phase 14).
- **Password reset is stricter than the mock:**
  - `verify-otp` returns `data.resetToken`;
  - `reset-password` needs `{email, resetToken, password}`;
  - `forgot-password` answers 202 even for unknown e-mails, so the mock's "No account found" error
    must not be shown.
- **Refresh:** call `POST /auth/refresh` on 401 and replace both tokens; refresh tokens are single use.
- **Logout:** call `POST /auth/logout {refreshToken}` before clearing local storage.
- **Shop header:** `X-Shop-Id` is honoured only for shops in the JWT `shop_ids` claim. CORS allows
  `http://localhost:4200` by default.

## What Phase 7 (Billing and POS Service) needs

1. **billing-service (8086):** the 16 catalog endpoints and internal `GET /internal/v1/invoices/{id}`
   and `/{id}/outstanding`.
   - **Preview:** prices from the product snapshot (via `POST /internal/v1/products/batch`, the first
     OpenFeign client, with Resilience4j and a service token from `/oauth2/token`).
   - **GST:** CGST + SGST within the state, IGST between states. The shop's state code comes from
     `GET /internal/v1/shops/{id}`; the customer's or place-of-supply state from the request.
   - **Money:** line discounts and bill discounts with `MoneyUtils` rounding, and a round-off line.
2. **Numbering:** gap-free invoice numbers per shop and financial year (`DateTimeUtils.financialYearLabel`),
   using the invoice and POS prefixes from `/settings/invoice`, with a locked sequence row.
3. **Saga:** reserve stock (`/internal/v1/inventory/reserve`, `reservationKey` = invoice ID) → payment
   (Phase 8) → commit, or release on failure or timeout. Phase 9 adds the persistent saga state and
   compensation tests.
4. **Documents:** PDF invoices and credit notes, and an 80 mm POS receipt.
5. **Returns:** sales returns create credit notes and return stock (inventory stock-in with a
   reference).
6. **Idempotency:** `Idempotency-Key` on `POST /invoices` and `/sales-returns`.
7. **Infrastructure still open:** Docker (MySQL Testcontainers, compose) and JDK 21 locally.
