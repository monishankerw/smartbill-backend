# user-service

Staff users of a tenant: roles, shop assignments, invitations and activation. Runs on port **8083**.
It owns *who may do what where*. The auth service puts that into tokens, driven by this service's
events.

## API

Endpoints, access rules and status are listed in [`API_CONTRACT.md`](../API_CONTRACT.md) (User Service
section). In brief:

- **Staff:** `/api/v1/users` (invite, list, get, `PUT`, `PATCH /{id}/status`, `/me`, `PUT /me`),
  `/{id}/shops` and `/{id}/roles` (GET/PUT).
- **Roles:** `/api/v1/roles`.
  - System roles: ID = name, read-only.
  - Tenant custom roles: ID = UUID, owner-managed, only tenant permissions. Deleting one is allowed
    only while nobody holds it.
- **Permissions:** `/api/v1/permissions`, the permission catalogue.
- **Internal:** `POST /internal/v1/users/access/validate` gives a fresh check of status, shop and
  permission for other services, because tokens can be up to 15 minutes old.

A staff member's token permissions are the defaults of their system roles plus the permissions of
their custom roles. Custom-role permissions travel to the auth service in `user.access-changed`
(`customPermissions`); changing a role's permissions re-publishes access for everyone holding it.

## Events

| Direction | Topic | Type |
|---|---|---|
| consumes | `smartbill.auth.user-registered` | Creates the owner's staff record with every active shop |
| consumes | `smartbill.tenant.shops` | Updates the shop read model. Owners gain new shops; a deactivated shop is removed from everyone |
| consumes | `smartbill.auth.credentials` | `auth.invitation-accepted` → `ACTIVE`; `auth.credential-rejected` → `INVITE_FAILED` |
| produces | `smartbill.user.staff` (key: user ID) | `user.staff-invited`, `user.access-changed` (full roles, shops and active flag) |

The handlers converge whatever order owner and shop events arrive in. All consumers are idempotent
and dead-letter to `<topic>.user-service.DLT`.

## Tests

`UserServiceIntegrationTest` (12 tests), plus `CatalogContractTest` which checks every catalog endpoint's
method and path. Together they cover:

- event ordering;
- invitations;
- manager limits;
- deactivation and reactivation events;
- invitation outcomes;
- shop deactivation;
- self-service limits;
- cross-tenant isolation;
- the role catalogue;
- custom roles;
- shop and role assignment endpoints;
- internal access validation.
