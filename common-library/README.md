# common-library

Shared **technical** building blocks for every SmartBill service. It contains no business entities
and no business logic.

| Package | Contents |
|---|---|
| `entity` | `BaseEntity` (UUIDv7 `id` stored as `CHAR(36)`, assignable before persist via `ensureId()`, UTC `createdAt`/`updatedAt`, `createdBy`/`updatedBy`, `@Version`). `TenantEntity` (Hibernate `@TenantId`: every query, `find` and bulk statement is limited to the session's tenant; immutable `tenant_id`; cross-tenant writes rejected) |
| `dto` | `ApiResponse<T>`, `PaginatedResponse<T>` (matches the Angular `Page<T>`), `FieldErrorDetail` |
| `exception` | `ErrorCode` plus `SmartBillException` and its subclasses `ResourceNotFoundException`, `BusinessException`, `ValidationException`, `DuplicateResourceException`, `UnauthorizedException`, `ForbiddenException` |
| `web` | `GlobalExceptionHandler` (servlet), `PageResponses` (Spring Data `Page` → `PaginatedResponse`) |
| `correlation` | `CorrelationIdUtils` (header `X-Request-Id`, MDC key `correlationId`, sanitising), `CorrelationIdFilter` |
| `tenant` | `TenantContext` (ThreadLocal) and `TenantPrincipal` |
| `security` | `JwtTenantClaimsExtractor`, `TenantContextFilter`, `SmartBillRole`, `JwtClaimNames`, `SmartBillJwtAuthenticationConverter` (roles → `ROLE_*`, permissions → authorities, scopes → `SCOPE_*`), `JsonSecurityErrorHandlers` (JSON 401/403) |
| `outbox` | Transactional outbox: `OutboxEventPublisher` (writes in the caller's transaction), `OutboxRelay` (claims rows with `FOR UPDATE SKIP LOCKED`, keeps order, exponential backoff, `FAILED` after max attempts, purges old rows), `KafkaOutboxMessageSender`, `EventEnvelope` |
| `jpa` | `TenantIdentifierResolver`: session tenant from `TenantContext`. SUPER_ADMIN without a tenant is root (sees all); no context sees nothing |
| `messaging` | `IdempotentEventProcessor`, `IncomingEventReader`/`IncomingEvent`, `ProcessedEvent`, `DeadLetterTopics`, Kafka `DefaultErrorHandler` (exponential retry, then `<topic>.<app>.DLT`; malformed or invalid events skip the retries) |
| `idempotency` | `IdempotencyService`: `Idempotency-Key` handling with claim, store and replay, 422 on a reused key, 409 while in progress, 24-hour retention. Enabled with `smartbill.idempotency.enabled=true` plus `db/smartbill-common/idempotency_keys.sql` |
| `util` | `IdGenerator` (UUIDv7), `ContactFormats`, `IndianStates` (GST state codes), `MoneyUtils` (BigDecimal, scale 2, HALF_UP, no `double` overloads), `DateTimeUtils` (UTC, IST day bounds, Indian financial year) |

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

## Tenant isolation

`TenantEntity` uses Hibernate's discriminator multi-tenancy. The tenant of a session is fixed when the
session opens, so the tenant context must be set **before** the transaction starts. In requests,
`TenantContextFilter` does this. In consumers, `IdempotentEventProcessor` does it, running as
`TenantPrincipal.system(tenantId)`. Use `TenantContext.callAs(...)` for other background work.
`TenantContext.requireShopAccess(shopId)` checks a shop against the token.

## Idempotent consumers

Enable with `smartbill.messaging.enabled=true` and include `db/smartbill-common/processed_events.sql`
in the service's migration. Then:

```java
@KafkaListener(topics = "...", groupId = "${spring.application.name}")
public void onMessage(ConsumerRecord<String, String> record) {
    IncomingEvent event = reader.read(record.value());
    processor.process("my-service", event, e -> handle(e.payload(MyPayload.class)));
}
```

Services must declare the `<topic>.<spring.application.name>.DLT` topics they consume from, because
the broker never auto-creates topics.

## Transactional outbox

Enable it per service with `smartbill.outbox.enabled=true`, and include the DDL in
`src/main/resources/db/smartbill-common/outbox_events.sql` in the service's Flyway migration. Then:

```java
outboxEventPublisher.publish(topic, "invoice", invoiceId, "billing.invoice-created", 1, tenantId, payload);
```

The call must be made inside the business transaction. The relay sends the `EventEnvelope` JSON as
the value and the aggregate ID as the key, with `eventId`, `eventType`, `tenantId` and
`X-Request-Id` as headers. Delivery is at-least-once, so consumers deduplicate on `eventId`.
Relay settings are under `smartbill.outbox.relay.*`.

## Tests

`../mvnw -pl common-library verify` runs the unit tests. They include an outbox test against H2 in MySQL mode with schema validation, and a `@DataJpaTest` on H2 that
checks auditing, versioning, cross-tenant write rejection and the tenant filter.
