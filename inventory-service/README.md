# inventory-service

Shop-wise stock for each tenant on port **8085**: the movement ledger, batches and expiry,
adjustments and damage, shop-to-shop transfers, and the stock reservations behind the billing saga.
Rows are tenant-isolated with Hibernate `@TenantId`; every operation also checks shop access.

## API

All 19 catalog endpoints and the 5 internal endpoints are implemented; see
[`API_CONTRACT.md`](../API_CONTRACT.md). Reads need `inventory:read` and writes need
`inventory:write`. Owners can act in every shop; other staff only in the shops in their token.

| Area | Notes |
|---|---|
| Stock | `GET /stock` (all visible shops; `shopId`, `q`) and `GET /stock/{productId}` (per-shop breakdown). Each row shows on hand, reserved, available, reorder level, a `lowStock` flag, weighted average cost and stock value |
| Receipts | `POST /opening-stock` (once per shop and product; 409 afterwards) and `POST /stock-in`. Lines may carry `unitCost`, `batchNo` and `expiryDate` |
| Removals | `POST /stock-out` (reason required) and `POST /damaged-stock` (BROKEN, SPOILED, EXPIRED, PEST, WATER, OTHER) |
| Adjustments | `POST /adjustments`: each line has either `countedQuantity` (physical count) or a signed `quantityChange` |
| Transfers | `POST /transfers` (REQUESTED), `/dispatch` (stock leaves the source, IN_TRANSIT), `/receive` (optionally fewer than dispatched; batches travel along) and `/cancel` (stock returns if it was in transit) |
| Queries | `/low-stock`, `/history` (`shopId`, `productId`, `type`, `fromDate`, `toDate`), `/batches`, `/expiring-stock?days=30`, `/expired-stock`, `GET /damaged-stock` |
| Internal | `reserve`, `commit`, `release`, `reservations/{id}` and `purchase-stock-in`. These need a service token with the tenant in `X-Tenant-Id` |

## Rules

- **Locking:** every change locks the stock row (`SELECT … FOR UPDATE`). Multi-line requests lock in
  product-ID order to avoid deadlocks.
- **Never negative:** on-hand, reserved and batch quantities never go negative (also enforced by
  database CHECK constraints). Removals beyond available stock get 409 `INSUFFICIENT_STOCK`.
- **Quantities:** `DECIMAL(14,3)`, but fractions are allowed only for decimal units. Products that
  don't track inventory, archived products (for receipts) and inactive shops are rejected.
- **Batches:** removals consume batches **first-expiry-first-out**, then unbatched stock, unless a
  `batchNo` is given. Each batch slice becomes its own movement row, so transfers move the same
  batches to the destination.
- **Idempotency-Key** is required on opening-stock, stock-in, stock-out, adjustments, transfers and
  damaged-stock:
  - a retry with the same key and body replays the first result (`Idempotent-Replayed: true`);
  - the same key with a different body is 422;
  - a concurrent duplicate is 409.
- **Reservations** (for the billing saga):
  - reserve is all-or-nothing and idempotent per `reservationKey`;
  - commit (SALE movement) and release are idempotent;
  - a reservation past its TTL (default 15 min) can't be committed;
  - a maintenance job expires it and returns the stock.

## Events

| Direction | Topic | Types |
|---|---|---|
| produces | `smartbill.inventory.stock` (key: product ID) | `inventory.stock-changed` (on hand, reserved, available after every change), `inventory.low-stock` (once each time available stock crosses the reorder level) |
| produces | `smartbill.inventory.reservations` (key: reservation ID) | `inventory.stock-reserved`, `inventory.reservation-committed`, `inventory.reservation-released`, `inventory.reservation-expired` |
| consumes | `smartbill.product.products`, `smartbill.tenant.shops` | Product read model (unit, decimal flag, tracking, reorder level, status) and shop read model (active). Idempotent; failures go to `…inventory-service.DLT` |

## Tests

- `StockOperationsIntegrationTest` (7 tests).
- `ReservationIntegrationTest` (5 tests).
- `CatalogContractTest` (25 tests).

They run on H2 in MySQL mode with the Flyway migration and schema validation, and cover:

- idempotent opening stock and replay; weighted average cost;
- first-expiry-first-out and batch-specific removal;
- unit, product and shop rules;
- adjustments, damage, low-stock events and history filters;
- expiring and expired batches;
- transfers: dispatch, partial receipt with batches, cancel in transit;
- shop-level access and tenant isolation;
- reservation idempotency, all-or-nothing reserve, commit, release, expiry;
- **concurrency:** 20 parallel reservations against 10 units → exactly 10 succeed; 15 parallel
  stock-outs against 10 units → exactly 10 succeed and stock never goes negative.
