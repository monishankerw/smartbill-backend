# auth-service

Identity and token service on port **8081**. It owns credentials and sessions. It signs RS256 access
tokens that the gateway and every service verify through the JWKS at `/oauth2/jwks`. It uses Spring
Authorization Server for the JWKS, the server metadata and service-to-service `client_credentials`
tokens.

## API (`/api/v1/auth`, every response is an `ApiResponse`)

| Method | Path | Auth | Purpose |
|---|---|---|---|
| POST | `/register` | public | Sign up a business owner. Creates the account (role `SHOP_OWNER`) and a new tenant ID, emits `auth.user-registered`, returns a session. **201** |
| POST | `/login` | public | E-mail + password (+ `remember`) → session |
| POST | `/refresh` | public | Rotate a refresh token → new session |
| POST | `/logout` | public (refresh token) | Revoke that session. Idempotent |
| POST | `/logout-all` | bearer | Revoke every session of the user |
| POST | `/forgot-password` | public | Send an OTP. Always **202**, so it does not reveal whether an account exists |
| POST | `/verify-otp` | public | OTP → single-use `resetToken` (10 min) |
| POST | `/reset-password` | public | `email` + `resetToken` + `password`. Signs out all sessions |
| POST | `/change-password` | bearer | `currentPassword` + `newPassword`. Signs out all sessions |
| GET | `/me` | bearer | Profile |
| POST | `/accept-invitation` | public | Invited staff: `{token, password}` → session |
| POST | `/oauth2/token` | client Basic | `client_credentials` for internal services |
| GET | `/oauth2/jwks`, `/.well-known/oauth-authorization-server` | public | Keys and metadata |

A session (register, login and refresh) returns:

```json
{"token":"<RS256 JWT>","tokenType":"Bearer","expiresAt":1765520000000,"expiresIn":900,
 "refreshToken":"<opaque>","refreshExpiresAt":1768112000000,
 "user":{"id":"…","tenantId":"…","name":"…","email":"…","phone":"+91…","role":"SHOP_OWNER",
         "roles":["SHOP_OWNER"],"shopId":null,"shopIds":[],"active":true,"emailVerified":false,"createdAt":"…"}}
```

Access-token claims are `iss`, `sub` (user ID), `aud` (`smartbill-api`), `exp`, `iat`, `nbf`, `jti`,
`tenant_id`, `roles`, `permissions` (defaults per role in `RolePermissions`), `shop_ids`, `email`
and `name`.

## Security design

- **Passwords:** BCrypt behind a delegating encoder, which upgrades old hashes on the next login.
  Policy: 8–128 characters, at least one letter and one digit, and not containing the e-mail name.
  An unknown e-mail costs the same hash check as a wrong password.
- **Lockout:** 5 failed sign-ins lock the account for 15 minutes (HTTP 423).
- **Rate limits** (Redis fixed windows, keys hashed):
  - login: 20/min per IP and 10 per 15 min per account;
  - register: 10/h per IP;
  - refresh: 60/min per IP;
  - forgot-password: 3 per 15 min per account and 10/h per IP;
  - verify-otp and reset-password: per IP.

  All limits are configurable. If Redis is down, requests are allowed (`fail-open`), and the lockout
  still applies.
- **Tokens:**
  - Access tokens last 15 minutes and are stateless.
  - Refresh tokens are 256-bit random values, stored only as SHA-256 hashes and single use. Rotation
    keeps a family; replaying a rotated token revokes the whole family (reuse detection). A family
    never outlives 90 days.
  - Concurrent refreshes of one token are serialised with a row lock. A test checks that exactly one
    succeeds.
  - Logout revokes refresh tokens. Access tokens already issued stay valid until they expire (at most 15 minutes).
- **Password reset:**
  - 6-digit OTP, hashed with its challenge ID, valid 10 minutes, at most 5 attempts.
  - A new request invalidates the previous OTP.
  - `verify-otp` issues a single-use reset token, also stored hashed.
  - The OTP reaches the notification service (Phase 13) through the outbox topic
    `smartbill.auth.password-reset-requested`, which keeps messages for 1 day.
- **Keys:** RSA ≥ 2048 bits from PEM files (`scripts/generate-jwt-keys.sh` makes 3072-bit keys).
  - The active key signs. Retired public keys can stay published under
    `smartbill.auth.jwt.previous-public-keys` for rotation.
  - `AUTH_JWT_GENERATE_DEV_KEY=true` creates an in-memory key, for local runs only.
- **Client IP:** Tomcat's RemoteIpValve (`forward-headers-strategy: native`) trusts `X-Forwarded-For`
  only from private-network proxies such as the gateway.

## Staff logins (Phase 4)

The auth service consumes `smartbill.user.staff` (idempotently; failures dead-letter to
`smartbill.user.staff.auth-service.DLT`):

- **`user.staff-invited`:**
  - Creates an `INVITED` account. Its password is an unusable random hash.
  - Issues a 7-day single-use link token, stored hashed, and emits `auth.invitation-issued` on
    `smartbill.auth.invitations` for the notification service.
  - Re-inviting revokes the earlier link.
  - An e-mail already used by another account is answered with `auth.credential-rejected` (`EMAIL_TAKEN`).
- **`user.access-changed`:**
  - Replaces roles and shops, which show up in the next token.
  - `active=false` disables the account and revokes every session; `true` re-enables it.
- **`/accept-invitation`:** sets the password, verifies the e-mail, emits `auth.invitation-accepted`
  and returns a session.

Guard rails: events can never grant `SUPER_ADMIN` or `SHOP_OWNER`, never change an owner's roles,
and never touch an account of a different tenant. Such events are rejected as malformed and
dead-lettered.

## Events (transactional outbox → Kafka)

| Topic | Type | Consumer |
|---|---|---|
| `smartbill.auth.user-registered` | `auth.user-registered` | tenant-service (Phase 4): create the tenant and primary shop |
| `smartbill.auth.password-reset-requested` | `auth.password-reset-requested` | notification-service: send the OTP |
| `smartbill.auth.password-changed` | `auth.password-changed` | notification-service: security notice |
| `smartbill.auth.invitations` | `auth.invitation-issued` | notification-service: e-mail the set-password link (7-day retention) |
| `smartbill.auth.credentials` | `auth.invitation-accepted`, `auth.credential-rejected` | user-service: staff status |

## Configuration

Settings are served by the config server from `auth-service.yml`. Environment variables:

| Variable | Purpose |
|---|---|
| `AUTH_DB_PASSWORD` | MySQL password for `smartbill_auth` |
| `AUTH_JWT_KEY_ID`, `AUTH_JWT_PRIVATE_KEY_LOCATION`, `AUTH_JWT_PUBLIC_KEY_LOCATION` | Signing key (e.g. `file:/run/secrets/jwt/private.pem`) |
| `AUTH_INTERNAL_CLIENT_SECRET` | Secret of the `smartbill-internal` client |
| `JWT_ISSUER_URI` | Token issuer; must match the gateway's |
| `REDIS_*`, `KAFKA_BOOTSTRAP_SERVERS`, `EUREKA_*`, `CONFIG_SERVER_*` | Infrastructure |

The schema is managed by Flyway (`db/migration`, V1 auth tables + outbox, V2 Spring Authorization
Server store). A scheduled job purges expired tokens hourly.

## Tests

`../mvnw -pl auth-service -am verify`:

- `AuthApiIntegrationTest` (20 tests) and `StaffAccountIntegrationTest` (6 tests): H2 in MySQL mode, with the real Flyway migrations and
  Hibernate schema validation.
- `RefreshTokenConcurrencyTest`.
- `UnitTests` (17).
- `AuthMySqlContainerTest`: real MySQL 8.4 via Testcontainers; skipped when Docker is not available.

Postman: `postman/SmartBill-Auth.postman_collection.json`.
