# common-library

Shared **technical** building blocks for every SmartBill service. It contains no business entities
and no business logic.

| Package | Contents |
|---|---|
| `entity` | `BaseEntity` (id, UTC `createdAt`/`updatedAt`, `createdBy`/`updatedBy`, `@Version`). `TenantEntity` (immutable `tenant_id` stamped from the tenant context, cross-tenant writes rejected, Hibernate filter `tenantFilter` for reads) |
| `dto` | `ApiResponse<T>`, `PaginatedResponse<T>` (matches the Angular `Page<T>`), `FieldErrorDetail` |
| `exception` | `ErrorCode` plus `SmartBillException` and its subclasses `ResourceNotFoundException`, `BusinessException`, `ValidationException`, `DuplicateResourceException`, `UnauthorizedException`, `ForbiddenException` |
| `web` | `GlobalExceptionHandler` (servlet), `PageResponses` (Spring Data `Page` → `PaginatedResponse`) |
| `correlation` | `CorrelationIdUtils` (header `X-Correlation-Id`, MDC key `correlationId`, sanitising), `CorrelationIdFilter` |
| `tenant` | `TenantContext` (ThreadLocal) and `TenantPrincipal` |
| `security` | `JwtTenantClaimsExtractor`, `TenantContextFilter`, `SmartBillRole`, `JwtClaimNames` |
| `util` | `MoneyUtils` (BigDecimal, scale 2, HALF_UP, no `double` overloads), `DateTimeUtils` (UTC, IST day bounds, Indian financial year) |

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

## Tests

`../mvnw -pl common-library verify` runs 52 unit tests. They include a `@DataJpaTest` on H2 that
checks auditing, versioning, cross-tenant write rejection and the tenant filter.
