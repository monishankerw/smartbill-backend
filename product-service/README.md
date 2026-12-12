# product-service

The product catalogue of each tenant: products, categories, brands and units, with GST/HSN details,
prices, search, CSV import and export, and images. Runs on port **8084**. Rows are tenant-isolated
with Hibernate `@TenantId`.

## API

All 26 catalog endpoints and the internal `POST /internal/v1/products/batch` are implemented; see
[`API_CONTRACT.md`](../API_CONTRACT.md). Reads need `product:read` and writes need `product:write`.

| Area | Notes |
|---|---|
| Products | `POST/GET/PUT/DELETE /api/v1/products[/{id}]`. `DELETE` archives. `PATCH /{id}/status` sets `ACTIVE`, `INACTIVE` or `ARCHIVED`. The list takes `q`, `categoryId`, `brandId`, `status`, `page`, `size` and `sort=field,dir` (name, sku, sellingPrice, mrp, createdAt, updatedAt); archived products are hidden unless `status=ARCHIVED` |
| Lookup | `GET /products/search?q=` (active only; name fragment, SKU prefix, exact SKU or barcode), `GET /products/barcode/{barcode}`, `GET /products/sku/{sku}` (case-insensitive) |
| CSV | `POST /products/import` (multipart `file`, `dryRun`) and `GET /products/export?format=csv`. See below |
| Images | `POST /products/{id}/images` (multipart `file`) and `DELETE /products/{id}/images/{imageId}`. The extension `GET …/images/{imageId}` serves the bytes |
| Categories | Tree up to 3 levels. Names are unique among siblings. No cycles allowed. Archiving is refused while sub-categories or products use the category |
| Brands, units | Names and codes are unique per tenant. Units carry `allowDecimal` (KG, L…). New tenants get 10 default units from `tenant.tenant-created` |

## Business rules

- **Money:** `BigDecimal` with 2 decimals; more decimals in a request are a 400. Response fields
  include `taxableUnitPrice`, the price before GST and cess (half-up rounding), as an invoice line
  shows it.
- **GST:** the rate must be one of 0, 0.1, 0.25, 1, 1.5, 3, 5, 6, 7.5, 12, 18, 28 or 40. Cess is 0–400%.
  The HSN/SAC code has 4, 6 or 8 digits.
- **MRP:** the selling price *including tax* may not exceed the MRP.
- **SKU:** stored upper-case and unique per tenant. It cannot be changed on `PUT`.
- **Barcode:** unique per tenant. Two tenants may use the same SKU or barcode.
- **Reorder level:** a fractional value needs a decimal unit.

## CSV

- **Columns:** `name, sku, barcode, category, brand, unit, hsnCode, gstRate, cessRate, mrp,
  purchasePrice, sellingPrice, priceIncludesTax, trackInventory, reorderLevel, description, status`.
  Required: name, sku, unit, gstRate, sellingPrice. Category and brand are matched by name, the unit
  by code.
- **Import:** upserts by SKU, all in one transaction.
  - Each bad row is reported as `{row, field, message}` and skipped.
  - Duplicate SKUs or barcodes inside the file are errors.
  - At most 5,000 rows and 2 MB.
  - `dryRun=true` validates and rolls back.
- **Export:** the same columns, so a file can be edited and re-imported. UTF-8 with BOM for Excel.
  Formula-like cells (`= + - @`) are prefixed with `'` to block CSV injection.

## Images

- PNG, JPEG or WebP, **detected from the file signature** (the declared content type is ignored).
- At most 2 MB and 5 per product.
- Stored under `smartbill.product.image-dir` (`PRODUCT_IMAGE_DIR`; a compose volume). Writes are
  atomic, and storage keys are generated server-side and checked against path traversal.
- An S3 adapter replaces the local store in Phase 16.

## Events

| Direction | Topic | Types |
|---|---|---|
| produces | `smartbill.product.products` (key: product ID) | `product.product-created`, `product.product-updated`, `product.price-changed` (only when prices, MRP, GST or cess change), `product.status-changed`. The payload is a full `ProductSnapshot` |
| consumes | `smartbill.tenant.tenants` | `tenant.tenant-created` seeds the default units. Idempotent; failures go to `…product-service.DLT` |

## Tests

- `ProductApiIntegrationTest` (9 tests).
- `ProductCsvAndImageIntegrationTest` (4 tests).
- `CatalogContractTest` (28 tests): every catalog endpoint's method and path, plus OpenAPI.
- `ProductUnitTests` (3 tests).

They run on H2 in MySQL mode with the Flyway migration and schema validation, and cover:

- unit seeding idempotency;
- validation and pricing;
- duplicate SKU and barcode handling;
- event emission rules;
- archive and status changes, search, sort and filters;
- category tree rules;
- permissions;
- cross-tenant isolation;
- the internal batch endpoint;
- CSV mixed-file import, dry run, export round-trip and formula escaping;
- image type, size and count limits.
