# common-library

Shared **technical** building blocks for every SmartBill service. It contains no business entities
and no business logic.

| Package | Contents |
|---|---|
| `entity` | `BaseEntity` (UUIDv7 `id` stored as `CHAR(36)`, assignable before persist via `ensureId()`, UTC `createdAt`/`updatedAt`, `createdBy`/`updatedBy`, `@Version`). `TenantEntity` (immutable `tenant_id` stamped from the tenant context, cross-tenant writes rejected, Hibernate filter `tenantFilter` for reads) |
| `dto` | `ApiResponse<T>`, `PaginatedResponse<T>` (matches the Angular `Page<T>`), `FieldErrorDetail` |
| `exception` | `ErrorCode` plus `SmartBillException` and its subclasses `ResourceNotFoundException`, `BusinessException`, `ValidationException`, `DuplicateResourceException`, `UnauthorizedException`, `ForbiddenException` |
| `web` | `GlobalExceptionHandler` (servlet), `PageResponses` (Spring Data `Page` → `PaginatedResponse`) |
| `correlation` | `CorrelationIdUtils` (header `X-Correlation-Id`, MDC key `correlationId`, sanitising), `CorrelationIdFilter` |
| `tenant` | `TenantContext` (ThreadLocal) and `TenantPrincipal` |
| `security` | `JwtTenantClaimsExtractor`, `TenantContextFilter`, `SmartBillRole`, `JwtClaimNames`, `SmartBillJwtAuthenticationConverter` (roles → `ROLE_*`, permissions → authorities, scopes → `SCOPE_*`), `JsonSecurityErrorHandlers` (JSON 401/403) |
| `outbox` | Transactional outbox: `OutboxEventPublisher` (writes in the caller's transaction), `OutboxRelay` (claims rows with `FOR UPDATE SKIP LOCKED`, keeps order, exponential backoff, `FAILED` after max attempts, purges old rows), `KafkaOutboxMessageSender`, `EventEnvelope` |
| `util` | `IdGenerator` (UUIDv7), `MoneyUtils` (BigDecimal, scale 2, HALF_UP, no `double` overloads), `DateTimeUtils` (UTC, IST day bounds, Indian financial year) |

## How services use it

Add the dependency. In servlet services the auto-configuration (`SmartBillCommonAutoConfiguration`)
registers:

- `CorrelationIdFilter` at the highest precedence;
- `GlobalExceptionHandler`;
- `TenantContextFilter` at order −90, after Spring Security's chain (−100). It only reads the
  verified `JwtAuthenticationToken`, and checks `X-Shop-Id` against the token's `shop_ids` claim.

None of this activates in the reactive gateway, which uses only the DTOs and utilities. Toggles:
`smartbill.common.correlation.enabled` and `smartbill.common.tenant-filter.enabled` (both default `true`).

Expected JWT claims: `sub` (user ID), `tenant_id` (required unless `SUPER_ADMIN`), `roles`,
`permissions`, `shop_ids`. Each list claim may be a JSON array or a space- or comma-separated string.

Persistence, servlet and security dependencies are `optional`, so a consumer gets only what it already uses.

## Transactional outbox

Enable it per service with `smartbill.outbox.enabled=true`, and include the DDL in
`src/main/resources/db/smartbill-common/outbox_events.sql` in the service's Flyway migration. Then:

```java
outboxEventPublisher.publish(topic, "invoice", invoiceId, "billing.invoice-created", 1, tenantId, payload);
```

The call must be made inside the business transaction. The relay sends the `EventEnvelope` JSON as
the value and the aggregate ID as the key, with `eventId`, `eventType`, `tenantId` and
`X-Correlation-Id` as headers. Delivery is at-least-once, so consumers deduplicate on `eventId`.
Relay settings are under `smartbill.outbox.relay.*`.

## Tests

`../mvnw -pl common-library verify` runs the unit tests. They include an outbox test against H2 in MySQL mode with schema validation, and a `@DataJpaTest` on H2 that
checks auditing, versioning, cross-tenant write rejection and the tenant filter.
