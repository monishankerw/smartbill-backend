#!/usr/bin/env python3
"""Generates API_CONTRACT.md and postman/SmartBill.postman_collection.json.

Source of truth for endpoint names and methods: docs/api-catalog.md (the user's catalog, verbatim).
Implementation status, deviations and examples live in this file: update IMPLEMENTED when a phase
lands (and its CatalogContractTest proves the mapping), then run:

    python3 scripts/api_contract.py
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CATALOG = ROOT / "docs" / "api-catalog.md"

# Service section heading in the catalog -> (service id, port, planned phase)
SERVICES = {
    "Auth Service": ("auth-service", 8081, 3),
    "Tenant Service": ("tenant-service", 8082, 4),
    "User Service": ("user-service", 8083, 4),
    "Product Service": ("product-service", 8084, 5),
    "Inventory Service": ("inventory-service", 8085, 6),
    "Billing Service": ("billing-service", 8086, 7),
    "Customer Service": ("customer-service", 8087, 10),
    "Supplier Service": ("supplier-service", 8088, 10),
    "Purchase Service": ("purchase-service", 8089, 11),
    "Payment Service": ("payment-service", 8090, 8),
    "Expense Service": ("expense-service", 8091, 11),
    "Report Service": ("report-service", 8092, 12),
    "Subscription Service": ("subscription-service", 8093, 13),
    "Notification Service": ("notification-service", 8094, 13),
    "Audit Service": ("audit-service", 8095, 13),
}
INTERNAL_SERVICE = {
    "Auth": "auth-service", "Tenant": "tenant-service", "User": "user-service", "Product": "product-service",
    "Inventory": "inventory-service", "Billing": "billing-service", "Customer": "customer-service",
    "Supplier": "supplier-service", "Payment": "payment-service", "Subscription": "subscription-service",
    "Notification": "notification-service", "Audit": "audit-service",
}
PHASE_OF = {sid: phase for (sid, _port, phase) in SERVICES.values()}
PORT_OF = {sid: port for (sid, port, _phase) in SERVICES.values()}

# Endpoints whose controller exists and whose mapping and behaviour are covered by tests.
IMPLEMENTED = {
    # auth-service (Phase 3, catalog alignment in Phase 4)
    "POST /api/v1/auth/register", "POST /api/v1/auth/login", "POST /api/v1/auth/logout", "POST /api/v1/auth/refresh",
    "POST /api/v1/auth/forgot-password", "POST /api/v1/auth/reset-password", "POST /api/v1/auth/change-password",
    "POST /api/v1/auth/send-otp", "POST /api/v1/auth/verify-otp", "POST /api/v1/auth/verify-email",
    "POST /api/v1/auth/verify-mobile", "GET /api/v1/auth/me", "GET /api/v1/auth/sessions",
    "DELETE /api/v1/auth/sessions/{id}",
    # tenant-service (Phase 4)
    "GET /api/v1/tenants", "GET /api/v1/tenants/me", "GET /api/v1/tenants/{id}", "PUT /api/v1/tenants/me",
    "PATCH /api/v1/tenants/{id}/status", "GET /api/v1/shops", "POST /api/v1/shops", "GET /api/v1/shops/{id}",
    "PUT /api/v1/shops/{id}", "PATCH /api/v1/shops/{id}/status", "GET /api/v1/shops/{id}/profile",
    "GET /api/v1/settings/business", "PUT /api/v1/settings/business", "GET /api/v1/settings/invoice",
    "PUT /api/v1/settings/invoice", "GET /api/v1/settings/tax", "PUT /api/v1/settings/tax",
    # user-service (Phase 4)
    "POST /api/v1/users", "GET /api/v1/users", "GET /api/v1/users/{id}", "PUT /api/v1/users/{id}",
    "PATCH /api/v1/users/{id}/status", "GET /api/v1/users/me", "PUT /api/v1/users/me", "GET /api/v1/users/{id}/shops",
    "PUT /api/v1/users/{id}/shops", "GET /api/v1/users/{id}/roles", "PUT /api/v1/users/{id}/roles",
    "POST /api/v1/roles", "GET /api/v1/roles", "PUT /api/v1/roles/{id}", "DELETE /api/v1/roles/{id}",
    "GET /api/v1/permissions", "PUT /api/v1/roles/{id}/permissions",
    # product-service (Phase 5)
    "POST /api/v1/products", "GET /api/v1/products", "GET /api/v1/products/{id}", "PUT /api/v1/products/{id}",
    "DELETE /api/v1/products/{id}", "GET /api/v1/products/search", "GET /api/v1/products/barcode/{barcode}",
    "GET /api/v1/products/sku/{sku}", "PATCH /api/v1/products/{id}/status", "POST /api/v1/products/import",
    "GET /api/v1/products/export", "POST /api/v1/products/{id}/images", "DELETE /api/v1/products/{id}/images/{imageId}",
    "POST /api/v1/categories", "GET /api/v1/categories", "GET /api/v1/categories/{id}", "PUT /api/v1/categories/{id}",
    "DELETE /api/v1/categories/{id}", "POST /api/v1/brands", "GET /api/v1/brands", "PUT /api/v1/brands/{id}",
    "DELETE /api/v1/brands/{id}", "POST /api/v1/units", "GET /api/v1/units", "PUT /api/v1/units/{id}",
    "DELETE /api/v1/units/{id}", "POST /internal/v1/products/batch",
    # inventory-service (Phase 6)
    "GET /api/v1/inventory/stock", "GET /api/v1/inventory/stock/{productId}", "POST /api/v1/inventory/opening-stock",
    "POST /api/v1/inventory/stock-in", "POST /api/v1/inventory/stock-out", "POST /api/v1/inventory/adjustments",
    "POST /api/v1/inventory/transfers", "GET /api/v1/inventory/transfers", "GET /api/v1/inventory/transfers/{id}",
    "POST /api/v1/inventory/transfers/{id}/dispatch", "POST /api/v1/inventory/transfers/{id}/receive",
    "POST /api/v1/inventory/transfers/{id}/cancel", "GET /api/v1/inventory/low-stock", "GET /api/v1/inventory/history",
    "GET /api/v1/inventory/batches", "GET /api/v1/inventory/expiring-stock", "GET /api/v1/inventory/expired-stock",
    "GET /api/v1/inventory/damaged-stock", "POST /api/v1/inventory/damaged-stock",
    "POST /internal/v1/inventory/reserve", "POST /internal/v1/inventory/commit", "POST /internal/v1/inventory/release",
    "GET /internal/v1/inventory/reservations/{id}", "POST /internal/v1/inventory/purchase-stock-in",
    # internal
    "POST /internal/v1/auth/accounts", "POST /internal/v1/auth/accounts/{id}/revoke-sessions",
    "POST /internal/v1/tenants", "GET /internal/v1/tenants/{id}/status", "GET /internal/v1/shops/{id}",
    "POST /internal/v1/users/access/validate",
}

PUBLIC = {
    "POST /api/v1/auth/register", "POST /api/v1/auth/login", "POST /api/v1/auth/logout", "POST /api/v1/auth/refresh",
    "POST /api/v1/auth/forgot-password", "POST /api/v1/auth/verify-otp", "POST /api/v1/auth/reset-password",
    "GET /api/v1/subscriptions/plans", "GET /api/v1/subscriptions/plans/{id}",
}

# Required permission/role per implemented endpoint (blank = any signed-in user of the tenant).
ACCESS = {
    "GET /api/v1/tenants": "`platform:admin`", "PUT /api/v1/tenants/me": "`settings:manage`",
    "PATCH /api/v1/tenants/{id}/status": "`platform:admin`", "POST /api/v1/shops": "SHOP_OWNER",
    "PUT /api/v1/shops/{id}": "`shop:manage` + shop access", "PATCH /api/v1/shops/{id}/status": "SHOP_OWNER",
    "PUT /api/v1/settings/business": "`settings:manage`", "PUT /api/v1/settings/invoice": "`settings:manage`",
    "PUT /api/v1/settings/tax": "`settings:manage`", "POST /api/v1/users": "`user:manage`",
    "GET /api/v1/users": "`user:manage`", "PATCH /api/v1/users/{id}/status": "`user:manage`",
    "PUT /api/v1/users/{id}/shops": "`user:manage`", "PUT /api/v1/users/{id}/roles": "`user:manage`",
    "POST /api/v1/roles": "SHOP_OWNER", "PUT /api/v1/roles/{id}": "SHOP_OWNER", "DELETE /api/v1/roles/{id}": "SHOP_OWNER",
    "PUT /api/v1/roles/{id}/permissions": "SHOP_OWNER",
}
for _key in list(IMPLEMENTED):
    if any(_key.split(" ")[1].startswith(p) for p in ("/api/v1/products", "/api/v1/categories", "/api/v1/brands", "/api/v1/units")):
        ACCESS[_key] = "`product:read`" if _key.startswith("GET") else "`product:write`"

for _key in list(IMPLEMENTED):
    if _key.split(" ")[1].startswith("/api/v1/inventory"):
        ACCESS[_key] = ("`inventory:read`" if _key.startswith("GET") else "`inventory:write`") + " + shop access"

MULTIPART = {"POST /api/v1/products/import", "POST /api/v1/products/{id}/images"}

IDEMPOTENCY_KEY = re.compile(r"^POST /api/v1/(payments|invoices|sales-returns|purchases|purchase-returns)"
                             r"|^POST /api/v1/inventory/(opening-stock|stock-in|stock-out|adjustments|transfers|damaged-stock)$"
                             r"|^POST /api/v1/payments/\{id\}/refunds|^POST /api/v1/subscriptions/(checkout|renew)")

EXTENSIONS = [
    ("POST", "/api/v1/auth/accept-invitation", "auth-service", "Invited staff set a password: `{token, password}` → session. Public."),
    ("POST", "/api/v1/auth/logout-all", "auth-service", "Revoke every session of the caller."),
    ("GET", "/api/v1/tenants/me/onboarding", "tenant-service", "Onboarding checklist."),
    ("POST", "/api/v1/tenants/me/onboarding/complete", "tenant-service", "Complete onboarding (422 lists missing steps). SHOP_OWNER."),
    ("POST", "/api/v1/shops/{id}/primary", "tenant-service", "Make a shop primary (the web client calls this). SHOP_OWNER."),
    ("POST", "/api/v1/users/{id}/resend-invitation", "user-service", "Re-issue an invitation link. `user:manage`."),
    ("GET", "/api/v1/products/{id}/images/{imageId}", "product-service", "Image bytes; the `url` of each image in product responses. `product:read`."),
    ("POST", "/oauth2/token", "auth-service", "Service-to-service `client_credentials` tokens. Private network only, not routed by the gateway."),
    ("GET", "/oauth2/jwks", "auth-service", "Public signing keys; the gateway and services verify JWTs with them. Private network only."),
]

EXAMPLES = {
    "POST /api/v1/auth/register": {"name": "Asha Verma", "email": "{{email}}", "phone": "+91 98765 43210",
                                   "password": "{{password}}", "businessName": "Verma Kirana Store", "gstin": "27ABCDE1234F1Z5"},
    "POST /api/v1/auth/login": {"email": "{{email}}", "password": "{{password}}", "remember": True},
    "POST /api/v1/auth/logout": {"refreshToken": "{{refreshToken}}"},
    "POST /api/v1/auth/refresh": {"refreshToken": "{{refreshToken}}"},
    "POST /api/v1/auth/forgot-password": {"email": "{{email}}"},
    "POST /api/v1/auth/verify-otp": {"email": "{{email}}", "otp": "{{otp}}"},
    "POST /api/v1/auth/reset-password": {"email": "{{email}}", "resetToken": "{{resetToken}}", "password": "{{password}}"},
    "POST /api/v1/auth/change-password": {"currentPassword": "{{password}}", "newPassword": "N3w-passphrase"},
    "POST /api/v1/auth/send-otp": {"purpose": "EMAIL_VERIFICATION"},
    "POST /api/v1/auth/verify-email": {"otp": "{{otp}}"},
    "POST /api/v1/auth/verify-mobile": {"otp": "{{otp}}"},
    "POST /api/v1/auth/accept-invitation": {"token": "{{invitationToken}}", "password": "Cashier-pass1"},
    "PUT /api/v1/tenants/me": {"businessName": "Verma Kirana Store", "phone": "+919876543210", "email": "{{email}}",
                               "address": "1 Station Road", "city": "Pune", "state": "Maharashtra", "pincode": "411001"},
    "PATCH /api/v1/tenants/{id}/status": {"status": "SUSPENDED", "reason": "Subscription unpaid"},
    "POST /api/v1/shops": {"name": "Pune Branch", "address": "12 MG Road", "city": "Pune", "state": "Maharashtra",
                           "pincode": "411001", "phone": "+919812345678", "managerName": "Ravi"},
    "PUT /api/v1/shops/{id}": {"name": "Pune Branch", "address": "12 MG Road", "city": "Pune", "state": "Maharashtra",
                               "pincode": "411001", "gstin": "27ABCDE1234F1Z5", "managerName": "Ravi"},
    "PATCH /api/v1/shops/{id}/status": {"status": "INACTIVE"},
    "PUT /api/v1/settings/business": {"businessName": "Verma Kirana Store", "phone": "+919876543210", "email": "{{email}}",
                                      "gstin": "27ABCDE1234F1Z5", "address": "1 Station Road", "city": "Pune",
                                      "state": "Maharashtra", "pincode": "411001"},
    "PUT /api/v1/settings/invoice": {"invoicePrefix": "INV", "posPrefix": "POS", "nextNumber": 1, "dueDays": 15,
                                     "showHsn": True, "showLogo": True, "terms": "", "footerNote": "Thank you!",
                                     "paperSize": "A4"},
    "PUT /api/v1/settings/tax": {"gstRegistered": True, "pricesIncludeTax": True, "defaultTaxRate": 18,
                                 "defaultSupply": "INTRA_STATE", "enableCess": False},
    "POST /api/v1/users": {"name": "Ravi Kumar", "email": "ravi@example.com", "phone": "9876511111", "role": "CASHIER",
                           "shopId": "{{shopId}}"},
    "PUT /api/v1/users/{id}": {"name": "Ravi Kumar", "phone": "9876511111"},
    "PATCH /api/v1/users/{id}/status": {"status": "DISABLED"},
    "PUT /api/v1/users/me": {"name": "Asha V.", "phone": "9876543210"},
    "PUT /api/v1/users/{id}/shops": {"shopIds": ["{{shopId}}"]},
    "PUT /api/v1/users/{id}/roles": {"roles": ["CASHIER", "{{roleId}}"]},
    "POST /api/v1/roles": {"name": "Stock Auditor", "description": "Reads stock and reports",
                           "permissions": ["inventory:read", "report:read"]},
    "PUT /api/v1/roles/{id}": {"name": "Stock Auditor", "description": "Reads stock and reports"},
    "PUT /api/v1/roles/{id}/permissions": {"permissions": ["inventory:read", "report:read", "product:read"]},
    "POST /api/v1/products": {"name": "Basmati Rice 1kg", "sku": "RICE-BAS-1", "barcode": "8901234567890",
                              "unitId": "{{unitId}}", "categoryId": "{{categoryId}}", "brandId": "{{brandId}}",
                              "hsnCode": "1006", "gstRate": 5, "cessRate": 0, "mrp": 130, "purchasePrice": 95,
                              "sellingPrice": 118, "priceIncludesTax": True, "trackInventory": True, "reorderLevel": 10},
    "PUT /api/v1/products/{id}": {"name": "Basmati Rice 1kg", "sku": "RICE-BAS-1", "barcode": "8901234567890",
                                  "unitId": "{{unitId}}", "hsnCode": "1006", "gstRate": 5, "mrp": 130,
                                  "purchasePrice": 95, "sellingPrice": 115, "priceIncludesTax": True, "reorderLevel": 10},
    "PATCH /api/v1/products/{id}/status": {"status": "INACTIVE"},
    "POST /api/v1/categories": {"name": "Staples", "parentId": "", "description": "Rice, dal, atta"},
    "PUT /api/v1/categories/{id}": {"name": "Staples", "description": "Rice, dal, atta, oil"},
    "POST /api/v1/brands": {"name": "India Gate"},
    "PUT /api/v1/brands/{id}": {"name": "India Gate", "description": "Basmati rice"},
    "POST /api/v1/units": {"code": "CRT", "name": "Crate", "allowDecimal": False},
    "PUT /api/v1/units/{id}": {"code": "CRT", "name": "Crate (24)", "allowDecimal": False},
    "POST /internal/v1/products/batch": {"ids": ["{{productId}}"]},
    "POST /api/v1/inventory/opening-stock": {"shopId": "{{shopId}}", "items": [
        {"productId": "{{productId}}", "quantity": 50, "unitCost": 95, "batchNo": "B-2612", "expiryDate": "2027-06-30"}]},
    "POST /api/v1/inventory/stock-in": {"shopId": "{{shopId}}", "reference": "SUP-INV-778", "items": [
        {"productId": "{{productId}}", "quantity": 25, "unitCost": 96}]},
    "POST /api/v1/inventory/stock-out": {"shopId": "{{shopId}}", "reason": "INTERNAL_USE", "items": [
        {"productId": "{{productId}}", "quantity": 1}]},
    "POST /api/v1/inventory/adjustments": {"shopId": "{{shopId}}", "reason": "COUNT_CORRECTION", "items": [
        {"productId": "{{productId}}", "countedQuantity": 72}]},
    "POST /api/v1/inventory/transfers": {"fromShopId": "{{shopId}}", "toShopId": "{{toShopId}}", "items": [
        {"productId": "{{productId}}", "quantity": 10}], "note": "Weekend demand"},
    "POST /api/v1/inventory/transfers/{id}/receive": {"items": [{"productId": "{{productId}}", "quantity": 10}]},
    "POST /api/v1/inventory/transfers/{id}/cancel": {"reason": "Not needed"},
    "POST /api/v1/inventory/damaged-stock": {"shopId": "{{shopId}}", "productId": "{{productId}}", "quantity": 2,
                                             "reason": "WATER", "note": "Roof leak"},
    "POST /internal/v1/inventory/reserve": {"reservationKey": "INV-{{$guid}}", "shopId": "{{shopId}}",
                                            "items": [{"productId": "{{productId}}", "quantity": 2}], "ttlSeconds": 900},
    "POST /internal/v1/inventory/commit": {"reservationId": "{{reservationId}}"},
    "POST /internal/v1/inventory/release": {"reservationId": "{{reservationId}}", "reason": "Payment failed"},
    "POST /internal/v1/inventory/purchase-stock-in": {"shopId": "{{shopId}}", "purchaseId": "PUR-1001", "items": [
        {"productId": "{{productId}}", "quantity": 24, "unitCost": 92, "batchNo": "P-1001", "expiryDate": "2027-09-30"}]},
    "POST /internal/v1/auth/accounts": {"userId": "{{userId}}", "name": "Meera", "email": "meera@example.com",
                                        "roles": ["CASHIER"], "shopIds": ["{{shopId}}"]},
    "POST /internal/v1/tenants": {"tenantId": "{{tenantId}}", "ownerUserId": "{{userId}}", "ownerName": "Asha Verma",
                                  "businessName": "Verma Kirana Store", "primaryShopId": "{{shopId}}"},
    "POST /internal/v1/users/access/validate": {"userId": "{{userId}}", "shopId": "{{shopId}}",
                                                "permission": "invoice:create"},
}

SAVE_SESSION = [
    "const body = pm.response.json();",
    "if (body.success && body.data) {",
    "  pm.collectionVariables.set('accessToken', body.data.token);",
    "  pm.collectionVariables.set('refreshToken', body.data.refreshToken);",
    "  pm.collectionVariables.set('userId', body.data.user.id);",
    "  pm.collectionVariables.set('tenantId', body.data.user.tenantId);",
    "  if (body.data.user.shopId) pm.collectionVariables.set('shopId', body.data.user.shopId);",
    "}",
]
TEST_SCRIPTS = {
    "POST /api/v1/auth/register": SAVE_SESSION,
    "POST /api/v1/auth/login": SAVE_SESSION,
    "POST /api/v1/auth/refresh": SAVE_SESSION,
    "POST /api/v1/auth/accept-invitation": SAVE_SESSION,
    "POST /api/v1/auth/verify-otp": ["pm.collectionVariables.set('resetToken', pm.response.json().data.resetToken);"],
    "POST /api/v1/roles": ["pm.collectionVariables.set('roleId', pm.response.json().data.id);"],
    "POST /api/v1/products": ["pm.collectionVariables.set('productId', pm.response.json().data.id);"],
    "POST /api/v1/categories": ["pm.collectionVariables.set('categoryId', pm.response.json().data.id);"],
    "POST /api/v1/brands": ["pm.collectionVariables.set('brandId', pm.response.json().data.id);"],
    "GET /api/v1/units": ["const pcs = pm.response.json().data.find(u => u.code === 'PCS');",
                          "if (pcs) pm.collectionVariables.set('unitId', pcs.id);"],
    "POST /api/v1/products/{id}/images": ["pm.collectionVariables.set('imageId', pm.response.json().data.id);"],
    "POST /api/v1/inventory/transfers": ["pm.collectionVariables.set('transferId', pm.response.json().data.id);"],
    "POST /internal/v1/inventory/reserve": ["pm.collectionVariables.set('reservationId', pm.response.json().data.id);"],
}

DEVIATIONS = [
    ("`POST /auth/reset-password`",
     "Body is `{email, resetToken, password}`. `resetToken` comes from `POST /auth/verify-otp`, is single use and valid "
     "for 10 minutes. Resetting with only an e-mail after an OTP step would let anyone reset an account, so the reset "
     "token is required. The web client must store and send it."),
    ("`POST /auth/verify-otp`", "This is step 2 of the password reset: `{email, otp}` → `{resetToken, expiresAt}`."),
    ("`POST /auth/send-otp`",
     "Requires a token: `{purpose: EMAIL_VERIFICATION | MOBILE_VERIFICATION}` sends an OTP to the caller's own e-mail "
     "or mobile, which `verify-email` / `verify-mobile` then check. Password-reset OTPs are sent by `forgot-password`, "
     "which answers 202 whether or not the account exists."),
    ("`POST /users`", "No password field: the person receives a set-password link (`POST /auth/accept-invitation`)."),
    ("Role IDs", "A role ID is a system role name (`CASHIER`, `MANAGER`, …) or a custom role's UUID. System roles are "
     "read-only: `PUT /roles/{id}` and `PUT /roles/{id}/permissions` on them return 422."),
    ("`PUT` on users", "`PUT /users/{id}` updates only the fields sent (name, phone, roles, shops). A full replacement "
     "would let an omitted field silently remove roles."),
    ("Error codes", "`errorCode` values come from one shared enum (`RESOURCE_NOT_FOUND`, `VALIDATION_FAILED`, "
     "`SHOP_ACCESS_DENIED`, …); the message names the resource. Per-resource codes such as `PRODUCT_NOT_FOUND` are not used."),
    ("`requestId`", "Echoes the caller's `X-Request-Id` if it is 8–64 characters of `[A-Za-z0-9._-]`; otherwise the "
     "gateway generates a UUID. Validation errors also carry `errors: [{field, message}]`."),
    ("Paging and sorting", "Lists return `data: {items, total, page, size, totalPages}` with a zero-based `page`. "
     "`sort=field,dir` works on products (fields: name, sku, sellingPrice, mrp, createdAt, updatedAt); unknown fields "
     "are a 400. Shops and users still use a fixed order (planned for Phase 15)."),
    ("`DELETE` on products, categories, brands and units", "Archives (soft delete) instead of removing: past invoices "
     "keep their references. Categories, brands and units in use by non-archived products cannot be archived (409)."),
    ("Idempotency-Key", "Required (400 without it) on the inventory POSTs marked 🔑. A retry with the same key and "
     "body replays the first result with `Idempotent-Replayed: true`; the same key with a different body is 422 "
     "`IDEMPOTENCY_KEY_REUSED`; a concurrent duplicate is 409 `IDEMPOTENCY_IN_PROGRESS`. Keys are kept for 24 hours per "
     "tenant. Transfer actions and the internal stock API are idempotent by state, `reservationKey` or `purchaseId` instead."),
    ("Inventory quantities", "Quantities are decimals with 3 places, but fractions are allowed only for decimal units "
     "(KG, L, …). Removals consume batches first-expiry-first-out unless `batchNo` is given. Stock never goes below zero "
     "or below what is reserved (409 `INSUFFICIENT_STOCK`)."),
    ("Product import and export", "`POST /products/import` takes a multipart `file` (CSV, at most 5,000 rows, 2 MB). It "
     "upserts by SKU, reports bad rows and skips them; `dryRun=true` only validates. `GET /products/export?format=csv` "
     "uses the same columns, UTF-8 with BOM, and prefixes formula-like cells with `'`."),
]

REMOVED = [
    "`GET /api/v1/settings` and the `businessProfile` key → `/settings/business`; payment and notification settings moved to their services",
    "`PATCH /api/v1/shops/{id}`, `DELETE /api/v1/shops/{id}`, `POST /api/v1/shops/{id}/activate` → `PUT /shops/{id}`, `PATCH /shops/{id}/status`",
    "`PATCH /api/v1/users/{id}`, `DELETE /api/v1/users/{id}`, `POST /api/v1/users/{id}/activate` → `PUT /users/{id}`, `PATCH /users/{id}/status`",
    "Public gateway routes for `/oauth2/**` and `/.well-known/**` (now private network only)",
]


def parse_catalog():
    """Returns ([(section, method, path, description)], [(service, method, path)], webhook_paths)."""
    text = CATALOG.read_text(encoding="utf-8")
    sections = re.split(r"^## ", text, flags=re.M)
    frontend, internal, webhooks = [], [], []
    for section in sections:
        title = section.splitlines()[0] if section else ""
        name = re.sub(r"^\d+\.\s*", "", title).split(" (")[0].strip()
        if name in SERVICES:
            for method, path, desc in re.findall(r"^\| (GET|POST|PUT|PATCH|DELETE) \| (\S+) \| (.+?) \|$", section, re.M):
                frontend.append((name, method, path, desc))
        elif name.startswith("Internal endpoints"):
            for svc, method, path in re.findall(r"^\| (\w+) \| (GET|POST|PUT|PATCH|DELETE) \| (\S+) \|$", section, re.M):
                internal.append((INTERNAL_SERVICE[svc], method, path))
        elif name.startswith("Payment webhooks"):
            webhooks = re.findall(r"(/webhooks/v1/[a-z]+/\{provider\})", section)
    return frontend, internal, webhooks


def status_of(key, service_id):
    if key in IMPLEMENTED:
        return "✅ Implemented"
    return f"Planned (Phase {PHASE_OF[service_id]})"


def write_contract(frontend, internal, webhooks):
    implemented_frontend = sum(1 for (_s, m, p, _d) in frontend if f"{m} {p}" in IMPLEMENTED)
    implemented_internal = sum(1 for (_s, m, p) in internal if f"{m} {p}" in IMPLEMENTED)
    lines = [
        "# SmartBill API Contract",
        "",
        "Generated by `scripts/api_contract.py` from `docs/api-catalog.md`, the user's catalog, which is kept verbatim. "
        "**Endpoint names and HTTP methods follow the catalog exactly.** Status is ✅ only when the controller exists "
        "and the service's `CatalogContractTest` proves the mapping; behaviour is covered by the service's integration tests.",
        "",
        f"- Frontend endpoints: **{implemented_frontend} of {len(frontend)} implemented**",
        f"- Internal endpoints: **{implemented_internal} of {len(internal)} implemented**",
        f"- Webhooks: {len(webhooks)} routed by the gateway (public, no JWT); handlers planned in Phases 8 and 13",
        "",
        "Base URL (via the gateway): `http://localhost:8080`. The Angular client talks only to the gateway.",
        "",
        "## Conventions",
        "",
        "**Request headers**",
        "",
        "| Header | When |",
        "|---|---|",
        "| `Authorization: Bearer <access token>` | Every endpoint except the public ones marked below |",
        "| `Content-Type: application/json` | Requests with a body |",
        "| `X-Request-Id: <uuid>` | Optional; echoed in the response header and the `requestId` field |",
        "| `X-Shop-Id: <shop id>` | Optional active shop; accepted only if the token's `shop_ids` grants it, otherwise 403 `SHOP_ACCESS_DENIED` |",
        "| `Idempotency-Key: <uuid>` | Required on money-, stock- and document-creating POSTs (payments, invoices, returns, stock changes, purchases, refunds, checkout); marked 🔑 below |",
        "",
        "`X-Tenant-Id` sent by a client is **removed by the gateway and ignored**. The tenant always comes from the "
        "verified token.",
        "",
        "**Response envelope** (every endpoint)",
        "",
        "```json",
        '{"success": true, "message": "OK", "data": {}, "requestId": "6f1c…", "timestamp": "2026-12-12T08:30:00Z"}',
        '{"success": false, "message": "Shop not found with id …", "errorCode": "RESOURCE_NOT_FOUND", "data": null,',
        ' "errors": [{"field": "name", "message": "must not be blank"}], "requestId": "…", "timestamp": "…"}',
        "```",
        "",
        "Lists: `GET …?page=0&size=20` → `data: {items, total, page, size, totalPages}`.",
        "",
        "**Status codes:**",
        "",
        "- 200, 201 (created), 202 (accepted, e.g. an OTP sent)",
        "- 400 `VALIDATION_FAILED`",
        "- 401 `UNAUTHORIZED` / `INVALID_TOKEN` / `INVALID_CREDENTIALS`",
        "- 403 `FORBIDDEN` / `SHOP_ACCESS_DENIED` / `ACCOUNT_DISABLED`",
        "- 404 `RESOURCE_NOT_FOUND` (also returned for another tenant's data)",
        "- 409 `DUPLICATE_RESOURCE` / `CONFLICT`",
        "- 413, 422 `BUSINESS_RULE_VIOLATION`, 423 `ACCOUNT_LOCKED`, 429 `RATE_LIMIT_EXCEEDED`",
        "- 503, 504",
        "",
        "**Internal endpoints** (`/internal/v1/**`):",
        "",
        "- Backend-to-backend only. The gateway **denies** `/internal/**` (a test checks this), so they are reachable "
        "only on the private network.",
        "- They require a **service token**: `client_credentials` from auth-service `/oauth2/token`, with scope "
        "`internal.read` for GET and `internal.write` otherwise. User tokens get 403.",
        "- The tenant a call acts for is sent in `X-Tenant-Id`, which is trusted only on internal paths with a service token.",
        "- Service tokens are refused (403) on `/api/**`.",
        "",
        "**Webhooks** (`/webhooks/v1/**`) are routed publicly without a JWT. The receiving service must verify "
        "the provider signature, the timestamp and the event ID, and must deduplicate retries (Phases 8 and 13).",
        "",
        "**Documentation:** each implemented service serves OpenAPI at `/v3/api-docs` and `/swagger-ui/index.html` "
        "on its own port. Disable these with `API_DOCS_ENABLED=false` in production.",
        "",
    ]
    by_section = {}
    for (section, method, path, desc) in frontend:
        by_section.setdefault(section, []).append((method, path, desc))
    for section, (sid, port, phase) in SERVICES.items():
        rows = by_section.get(section, [])
        done = sum(1 for (m, p, _d) in rows if f"{m} {p}" in IMPLEMENTED)
        lines += [f"## {section} (`{sid}`, {port}): {done}/{len(rows)} implemented", "",
                  "| Method | Endpoint | Description | Access | Status |", "|---|---|---|---|---|"]
        for (method, path, desc) in rows:
            key = f"{method} {path}"
            access = "public" if key in PUBLIC else ACCESS.get(key, "signed in" if key in IMPLEMENTED else "")
            flag = " 🔑" if IDEMPOTENCY_KEY.search(key) else ""
            lines.append(f"| {method} | `{path}`{flag} | {desc} | {access} | {status_of(key, sid)} |")
        lines.append("")
    lines += ["## Internal endpoints (backend-to-backend)", "", "| Service | Method | Endpoint | Status |", "|---|---|---|---|"]
    for (sid, method, path) in internal:
        lines.append(f"| {sid} | {method} | `{path}` | {status_of(f'{method} {path}', sid)} |")
    lines += ["", "## Webhooks", "", "| Method | Endpoint | Routed to | Status |", "|---|---|---|---|"]
    for path in webhooks:
        target = "notification-service" if "/notifications/" in path else "payment-service"
        lines.append(f"| POST | `{path}` | {target} | Gateway route ✅; handler planned (Phase {PHASE_OF[target]}) |")
    lines += ["", "## Extensions (not in the catalog, documented here)", "", "| Method | Endpoint | Service | Purpose |",
              "|---|---|---|---|"]
    for (method, path, sid, purpose) in EXTENSIONS:
        lines.append(f"| {method} | `{path}` | {sid} | {purpose} |")
    lines += ["", "## Deviations from the catalog", "", "| Item | Decision |", "|---|---|"]
    for (item, decision) in DEVIATIONS:
        lines.append(f"| {item} | {decision} |")
    lines += ["", "## Removed when adopting the catalog", ""] + [f"- {r}" for r in REMOVED]
    lines += ["", "## Infrastructure and monitoring", "",
              "| Endpoint | Status |", "|---|---|",
              "| Gateway `GET /actuator/health` | ✅ public |",
              "| Eureka `GET /eureka/apps`, `/eureka/apps/{application}` | ✅ HTTP Basic |",
              "| Config server `GET /{application}/{profile}[/{label}]` | ✅ HTTP Basic |",
              "| `/actuator/health`, `/health/liveness`, `/health/readiness`, `/actuator/info` on every service | ✅ public (for probes) |",
              "| `/actuator/metrics`, `/actuator/prometheus` | ✅ exposed on auth, tenant, user, product and inventory; need a token. Network-restricted scraping is planned for Phase 16 |",
              "| `/v3/api-docs`, `/swagger-ui/index.html` | ✅ auth, tenant, user, product and inventory; planned for the other services |",
              ""]
    (ROOT / "API_CONTRACT.md").write_text("\n".join(lines), encoding="utf-8")


def postman_path(path):
    """`/api/v1/shops/{id}` → `{{baseUrl}}/api/v1/shops/{{shopId}}`-style segments."""
    names = {"tenants": "tenantId", "shops": "shopId", "users": "userId", "roles": "roleId", "sessions": "sessionId",
             "accounts": "userId", "products": "productId", "categories": "categoryId", "brands": "brandId",
             "units": "unitId", "transfers": "transferId", "invoices": "invoiceId", "sales-returns": "salesReturnId",
             "credit-notes": "creditNoteId", "customers": "customerId", "suppliers": "supplierId",
             "purchase-orders": "purchaseOrderId", "purchases": "purchaseId", "purchase-returns": "purchaseReturnId",
             "payments": "paymentId", "refunds": "refundId", "jobs": "reconciliationJobId",
             "settlements": "settlementId", "expenses": "expenseId", "expense-categories": "expenseCategoryId",
             "plans": "planId", "notifications": "notificationId", "templates": "templateId", "logs": "auditLogId",
             "reservations": "reservationId"}
    segments = path.strip("/").split("/")
    out = []
    for i, segment in enumerate(segments):
        if segment == "{id}":
            out.append("{{" + names.get(segments[i - 1], "id") + "}}")
        elif segment.startswith("{"):
            out.append("{{" + segment[1:-1] + "}}")
        else:
            out.append(segment)
    return out


def request_item(name, method, base_var, path, status, auth, extra_headers=(), description=""):
    key = f"{method} {path}"
    segments = postman_path(path)
    headers = [{"key": "X-Request-Id", "value": "{{$guid}}"}] + list(extra_headers)
    if IDEMPOTENCY_KEY.search(key):
        headers.append({"key": "Idempotency-Key", "value": "{{$guid}}"})
    request = {"method": method, "header": headers,
               "url": {"raw": "{{" + base_var + "}}/" + "/".join(segments), "host": ["{{" + base_var + "}}"],
                       "path": segments},
               "description": (description + "\n\n" if description else "") + f"Status: {status}."}
    if auth == "bearer":
        request["auth"] = {"type": "bearer", "bearer": [{"key": "token", "value": "{{accessToken}}", "type": "string"}]}
    elif auth == "service":
        request["auth"] = {"type": "bearer", "bearer": [{"key": "token", "value": "{{serviceToken}}", "type": "string"}]}
    else:
        request["auth"] = {"type": "noauth"}
    if key in MULTIPART:
        request["body"] = {"mode": "formdata", "formdata": [{"key": "file", "type": "file", "src": []}]}
    elif key in EXAMPLES:
        request["header"].append({"key": "Content-Type", "value": "application/json"})
        request["body"] = {"mode": "raw", "raw": json.dumps(EXAMPLES[key], indent=2), "options": {"raw": {"language": "json"}}}
    item = {"name": name if "Implemented" in status else f"(planned) {name}", "request": request}
    if key in TEST_SCRIPTS:
        item["event"] = [{"listen": "test", "script": {"type": "text/javascript", "exec": TEST_SCRIPTS[key]}}]
    return item


def write_postman(frontend, internal, webhooks):
    folders = []
    by_section = {}
    for (section, method, path, desc) in frontend:
        by_section.setdefault(section, []).append((method, path, desc))
    for section, (sid, _port, _phase) in SERVICES.items():
        items = []
        for (method, path, desc) in by_section.get(section, []):
            key = f"{method} {path}"
            auth = "none" if key in PUBLIC else "bearer"
            items.append(request_item(f"{method} {path.replace('/api/v1', '')} · {desc}", method, "baseUrl", path,
                                      status_of(key, sid), auth))
        for (method, path, esid, purpose) in EXTENSIONS:
            if esid == sid and path.startswith("/api/"):
                auth = "none" if path.endswith("accept-invitation") else "bearer"
                items.append(request_item(f"{method} {path.replace('/api/v1', '')} · extension", method, "baseUrl", path,
                                          "✅ Implemented (extension)", auth, description=purpose))
        folders.append({"name": f"{section} ({sid})", "item": items})
    internal_items = [{
        "name": "Get service token (client_credentials)",
        "request": {"method": "POST", "header": [],
                    "auth": {"type": "basic", "basic": [
                        {"key": "username", "value": "{{internalClientId}}", "type": "string"},
                        {"key": "password", "value": "{{internalClientSecret}}", "type": "string"}]},
                    "body": {"mode": "urlencoded", "urlencoded": [
                        {"key": "grant_type", "value": "client_credentials"},
                        {"key": "scope", "value": "internal.read internal.write"}]},
                    "url": {"raw": "{{authServiceUrl}}/oauth2/token", "host": ["{{authServiceUrl}}"], "path": ["oauth2", "token"]},
                    "description": "Private network only. Stores {{serviceToken}}."},
        "event": [{"listen": "test", "script": {"type": "text/javascript",
                                                "exec": ["pm.collectionVariables.set('serviceToken', pm.response.json().access_token);"]}}],
    }]
    for (sid, method, path) in internal:
        var = sid.replace("-service", "") + "ServiceUrl"
        internal_items.append(request_item(f"{method} {path} ({sid})", method, var, path, status_of(f"{method} {path}", sid),
                                           "service", extra_headers=[{"key": "X-Tenant-Id", "value": "{{tenantId}}"}]))
    folders.append({"name": "Internal (backend-to-backend, private network)", "item": internal_items})
    webhook_items = []
    for path in webhooks:
        target = "notification-service" if "/notifications/" in path else "payment-service"
        webhook_items.append(request_item(f"POST {path}", "POST", "baseUrl", path,
                                          f"gateway route ✅, handler planned (Phase {PHASE_OF[target]})", "none",
                                          description="Provider callback; signature verification happens in " + target + "."))
    folders.append({"name": "Webhooks (provider callbacks)", "item": webhook_items})

    variables = [{"key": "baseUrl", "value": "http://localhost:8080"}]
    for sid, port in sorted(PORT_OF.items(), key=lambda kv: kv[1]):
        variables.append({"key": sid.replace("-service", "") + "ServiceUrl", "value": f"http://localhost:{port}"})
    for key in ["email", "password", "accessToken", "refreshToken", "serviceToken", "tenantId", "shopId", "userId",
                "roleId", "sessionId", "productId", "categoryId", "brandId", "unitId", "imageId", "toShopId", "transferId", "reservationId", "otp", "resetToken", "invitationToken", "internalClientSecret"]:
        variables.append({"key": key, "value": {"email": "owner@example.com", "password": "Str0ng-passphrase"}.get(key, "")})
    variables.append({"key": "internalClientId", "value": "smartbill-internal"})
    collection = {
        "info": {"name": "SmartBill", "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json",
                 "description": "All SmartBill frontend (via the gateway), internal and webhook APIs from the catalog. "
                                "Requests named '(planned)' are not implemented yet. Run Register or Login first; the "
                                "test scripts store tokens and IDs. Placeholder credentials only."},
        "item": folders,
        "variable": variables,
    }
    out = ROOT / "postman" / "SmartBill.postman_collection.json"
    out.write_text(json.dumps(collection, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return sum(len(f["item"]) for f in folders)


def main():
    frontend, internal, webhooks = parse_catalog()
    if len(frontend) < 200 or len(internal) != 23 or len(webhooks) != 4:
        sys.exit(f"Catalog parse looks wrong: {len(frontend)} frontend, {len(internal)} internal, {len(webhooks)} webhooks")
    unknown = IMPLEMENTED - {f"{m} {p}" for (_s, m, p, _d) in frontend} - {f"{m} {p}" for (_s, m, p) in internal}
    if unknown:
        sys.exit(f"IMPLEMENTED lists endpoints that are not in the catalog: {sorted(unknown)}")
    write_contract(frontend, internal, webhooks)
    requests = write_postman(frontend, internal, webhooks)
    print(f"{len(frontend)} frontend, {len(internal)} internal, {len(webhooks)} webhooks; "
          f"{len(IMPLEMENTED)} implemented; {requests} Postman requests")


if __name__ == "__main__":
    main()
