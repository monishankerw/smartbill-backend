# tenant-service

Tenants (businesses), their business profile, shops and branches, tenant-wide settings and the
onboarding checklist. Runs on port **8082**. Each tenant's rows are isolated by Hibernate
`@TenantId`, with the tenant taken from the verified JWT.

## API (bearer token; every response is an `ApiResponse`)

| Method | Path | Who | Purpose |
|---|---|---|---|
| GET | `/api/v1/tenants/me` | any user | The caller's business |
| GET | `/api/v1/tenants/me/onboarding` | any user | Checklist: business address, primary shop address, tax and invoice settings |
| POST | `/api/v1/tenants/me/onboarding/complete` | `SHOP_OWNER` | Completes onboarding; returns **422** listing any missing steps |
| GET | `/api/v1/tenants?q&page&size` | `platform:admin` | All tenants (SUPER_ADMIN) |
| GET | `/api/v1/shops?q&active&page&size` | any user | Owners see every shop; other staff see only the shops in their token |
| GET | `/api/v1/shops/{id}` | any user | **403** `SHOP_ACCESS_DENIED` outside the caller's shops |
| POST | `/api/v1/shops` | `SHOP_OWNER` | New branch. The code is generated (`BR01`…) unless given; the GST state code comes from the GSTIN or the state name |
| PATCH | `/api/v1/shops/{id}` | `shop:manage` + shop access | Partial update |
| POST | `/api/v1/shops/{id}/primary` | `SHOP_OWNER` | Make this the primary shop |
| DELETE | `/api/v1/shops/{id}` | `SHOP_OWNER` | Deactivate. A soft delete; the primary shop cannot be deactivated |
| POST | `/api/v1/shops/{id}/activate` | `SHOP_OWNER` | Reactivate |
| GET | `/api/v1/settings`, `/api/v1/settings/{key}` | any user | `businessProfile`, `invoice`, `tax`, `payment`, `notifications`. Defaults apply until a section is saved |
| PUT | `/api/v1/settings/{key}` | `settings:manage` | Validated. For example, the GSTIN, PAN, IFSC and UPI ID formats are checked, `defaultMode` must be one of the enabled modes, and the logo must be a PNG, JPEG or WebP data URL of at most about 256 KB |

Shop and settings field names match the Angular client (`Shop`, `AppSettings`).

## Events

| Direction | Topic | Type |
|---|---|---|
| consumes | `smartbill.auth.user-registered` | `auth.user-registered`. Creates the tenant (ID = the token's `tenant_id`) and a primary shop `MAIN`. Idempotent; malformed events go to `…tenant-service.DLT` |
| produces | `smartbill.tenant.tenants` | `tenant.tenant-created`, `tenant.profile-updated`, `tenant.onboarding-completed` |
| produces | `smartbill.tenant.shops` | `tenant.shop-created`, `tenant.shop-updated`. Carries the full shop state including `stateCode`, `primary` and `active` |

## Tests

- `TenantServiceIntegrationTest` (10 tests): H2 in MySQL mode with Flyway migrations and schema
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
