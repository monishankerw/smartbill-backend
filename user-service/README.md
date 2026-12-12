# user-service

Staff users of a tenant: roles, shop assignments, invitations and activation. Runs on port **8083**.
It owns *who may do what where*. The auth service puts that into tokens, driven by this service's
events.

## API

| Method | Path | Who | Purpose |
|---|---|---|---|
| GET | `/api/v1/users?q&role&status&page&size` | `user:manage` | Owners see every staff member; managers see people sharing one of their shops |
| GET | `/api/v1/users/me` | any user | Own staff profile |
| GET | `/api/v1/users/{id}` | any user | Self, or staff visible to the caller (otherwise **404**) |
| POST | `/api/v1/users` | `user:manage` | Invite: `{name, email, phone, role \| roles, shopId \| shopIds}` → status `INVITED` |
| PATCH | `/api/v1/users/{id}` | self (name, phone) or `user:manage` | Roles, shops, `active` |
| DELETE | `/api/v1/users/{id}` | `user:manage` | Deactivate. The auth service revokes their sessions |
| POST | `/api/v1/users/{id}/activate` | `user:manage` | Reactivate |
| POST | `/api/v1/users/{id}/resend-invitation` | `user:manage` | Re-issue the invitation link |
| GET | `/api/v1/roles` | any user | Roles, their default permissions and `assignableByYou` |

**Rules** (`StaffPolicy`):

- Owners assign MANAGER, CASHIER, ACCOUNTANT and INVENTORY_MANAGER.
- Managers assign only CASHIER and INVENTORY_MANAGER, only within their own shops, and only to staff
  already inside that reach.
- Nobody changes their own access.
- Owner accounts are never managed here.
- Shops must be active shops of the tenant, checked against a local read model of shop events.
- E-mails are unique per tenant. Global uniqueness is enforced by the auth service, which reports
  `EMAIL_TAKEN` back, and the staff member's status becomes `INVITE_FAILED`.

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

`UserServiceIntegrationTest` (9 tests) covers:

- event ordering;
- invitations;
- manager limits;
- deactivation and reactivation events;
- invitation outcomes;
- shop deactivation;
- self-service limits;
- cross-tenant isolation;
- the role catalogue.
