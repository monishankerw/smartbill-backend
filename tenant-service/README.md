# tenant-service

Tenants (businesses), their business profile, shops and branches, tenant-wide settings and the
onboarding checklist. Runs on port **8082**. Each tenant's rows are isolated by Hibernate
`@TenantId`, with the tenant taken from the verified JWT.

## API

Endpoints, access rules and status are listed in [`API_CONTRACT.md`](../API_CONTRACT.md) (Tenant Service
section and internal endpoints). In brief:

- **Businesses:** `/api/v1/tenants` (platform list), `/me`, `/{id}`, `PUT /me`, `PATCH /{id}/status`.
- **Shops:** `/api/v1/shops` (owners see every shop; staff see only the shops in their token), `/{id}`,
  `PUT /{id}`, `PATCH /{id}/status` (`ACTIVE`/`INACTIVE`; the primary shop cannot be deactivated),
  `/{id}/profile` (identity printed on invoices).
- **Settings:** `/api/v1/settings/business|invoice|tax`, validated. Payment and notification settings
  belong to their own services.
- **Internal:** `POST /internal/v1/tenants` (synchronous, idempotent onboarding),
  `GET /internal/v1/tenants/{id}/status`, `GET /internal/v1/shops/{id}` (tenant from `X-Tenant-Id`).
- **Extensions:** `POST /shops/{id}/primary`, and `/tenants/me/onboarding` (+ `/complete`).

The primary shop is created with the ID the auth service already put in the owner's first token
(`primaryShopId` in `auth.user-registered`), so a new owner can use their shop immediately.

## Events

| Direction | Topic | Type |
|---|---|---|
| consumes | `smartbill.auth.user-registered` | `auth.user-registered`. Creates the tenant (ID = the token's `tenant_id`) and a primary shop `MAIN`. Idempotent; malformed events go to `…tenant-service.DLT` |
| produces | `smartbill.tenant.tenants` | `tenant.tenant-created`, `tenant.profile-updated`, `tenant.onboarding-completed` |
| produces | `smartbill.tenant.shops` | `tenant.shop-created`, `tenant.shop-updated`. Carries the full shop state including `stateCode`, `primary` and `active` |

## Tests

- `CatalogContractTest`: every catalog endpoint is mapped with that method.
- `TenantServiceIntegrationTest` (11 tests, including internal endpoints and tenant status): H2 in MySQL mode with Flyway migrations and schema
  validation. It covers:
  - onboarding idempotency;
  - shop rules;
  - staff visibility;
  - **cross-tenant isolation**: another tenant's shop is a 404 even by ID, a forged `X-Shop-Id` is a
    403, and a client-supplied `X-Tenant-Id` is ignored;
  - settings validation and onboarding completion.
- `TenantKafkaEndToEndTest`: an in-JVM KRaft broker (`@EmbeddedKafka`, no Docker). It covers
  registration event → listener → outbox relay → `smartbill.tenant.shops`, and a poison message →
  dead-letter topic.
