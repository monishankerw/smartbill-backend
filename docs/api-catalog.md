# SmartBill: API catalog supplied by the user (2026-12-12)

Verbatim endpoint content from the user's pasted catalog. Source for `API_CONTRACT.md`.
Base URL: `http://localhost:8080/api/v1` (prod example `https://api.smartbill.example/api/v1`). Angular talks only to the gateway.

Services/ports: api-gateway 8080, discovery-server 8761, config-server 8888, auth-service 8081, tenant-service 8082,
user-service 8083, product-service 8084, inventory-service 8085, billing-service 8086, customer-service 8087,
supplier-service 8088, purchase-service 8089, payment-service 8090, expense-service 8091, report-service 8092,
subscription-service 8093, notification-service 8094, audit-service 8095.

## 1. Auth Service (8081)
| Method | Endpoint | Description |
|---|---|---|
| POST | /api/v1/auth/register | Register business owner |
| POST | /api/v1/auth/login | User login |
| POST | /api/v1/auth/logout | User logout |
| POST | /api/v1/auth/refresh | Refresh access token |
| POST | /api/v1/auth/forgot-password | Forgot password |
| POST | /api/v1/auth/reset-password | Reset password |
| POST | /api/v1/auth/change-password | Change password |
| POST | /api/v1/auth/send-otp | Send OTP |
| POST | /api/v1/auth/verify-otp | Verify OTP |
| POST | /api/v1/auth/verify-email | Verify email |
| POST | /api/v1/auth/verify-mobile | Verify mobile |
| GET | /api/v1/auth/me | Current authenticated user |
| GET | /api/v1/auth/sessions | Active login sessions |
| DELETE | /api/v1/auth/sessions/{id} | Revoke session |

## 2. Tenant Service (8082)
| Method | Endpoint | Description |
|---|---|---|
| GET | /api/v1/tenants | All businesses (platform admin) |
| GET | /api/v1/tenants/me | Current business |
| GET | /api/v1/tenants/{id} | Business details |
| PUT | /api/v1/tenants/me | Update business |
| PATCH | /api/v1/tenants/{id}/status | Change business status |
| GET | /api/v1/shops | All accessible shops |
| POST | /api/v1/shops | Create shop |
| GET | /api/v1/shops/{id} | Shop details |
| PUT | /api/v1/shops/{id} | Update shop |
| PATCH | /api/v1/shops/{id}/status | Change shop status |
| GET | /api/v1/shops/{id}/profile | Shop profile |
| GET | /api/v1/settings/business | Business settings |
| PUT | /api/v1/settings/business | Update business settings |
| GET | /api/v1/settings/invoice | Invoice settings |
| PUT | /api/v1/settings/invoice | Update invoice settings |
| GET | /api/v1/settings/tax | Tax settings |
| PUT | /api/v1/settings/tax | Update tax settings |

## 3. User Service (8083)
| Method | Endpoint | Description |
|---|---|---|
| POST | /api/v1/users | Create user |
| GET | /api/v1/users | All users |
| GET | /api/v1/users/{id} | User details |
| PUT | /api/v1/users/{id} | Update user |
| PATCH | /api/v1/users/{id}/status | Activate/deactivate user |
| GET | /api/v1/users/me | Current user profile |
| PUT | /api/v1/users/me | Update profile |
| GET | /api/v1/users/{id}/shops | Assigned shops |
| PUT | /api/v1/users/{id}/shops | Assign shops |
| GET | /api/v1/users/{id}/roles | Assigned roles |
| PUT | /api/v1/users/{id}/roles | Assign roles |
| POST | /api/v1/roles | Create role |
| GET | /api/v1/roles | All roles |
| PUT | /api/v1/roles/{id} | Update role |
| DELETE | /api/v1/roles/{id} | Delete unused custom role |
| GET | /api/v1/permissions | All permissions |
| PUT | /api/v1/roles/{id}/permissions | Assign permissions |

## 4. Product Service (8084)
| Method | Endpoint | Description |
|---|---|---|
| POST | /api/v1/products | Add product |
| GET | /api/v1/products | All products |
| GET | /api/v1/products/{id} | Product details |
| PUT | /api/v1/products/{id} | Update product |
| DELETE | /api/v1/products/{id} | Archive product |
| GET | /api/v1/products/search | Search product |
| GET | /api/v1/products/barcode/{barcode} | Search by barcode |
| GET | /api/v1/products/sku/{sku} | Search by SKU |
| PATCH | /api/v1/products/{id}/status | Product status |
| POST | /api/v1/products/import | Bulk product import |
| GET | /api/v1/products/export | Export products |
| POST | /api/v1/products/{id}/images | Upload image |
| DELETE | /api/v1/products/{id}/images/{imageId} | Remove image |
| POST | /api/v1/categories | Create category |
| GET | /api/v1/categories | All categories |
| GET | /api/v1/categories/{id} | Category details |
| PUT | /api/v1/categories/{id} | Update category |
| DELETE | /api/v1/categories/{id} | Archive category |
| POST | /api/v1/brands | Create brand |
| GET | /api/v1/brands | All brands |
| PUT | /api/v1/brands/{id} | Update brand |
| DELETE | /api/v1/brands/{id} | Archive brand |
| POST | /api/v1/units | Create unit |
| GET | /api/v1/units | All units |
| PUT | /api/v1/units/{id} | Update unit |
| DELETE | /api/v1/units/{id} | Archive unit |

## 5. Inventory Service (8085)
| Method | Endpoint | Description |
|---|---|---|
| GET | /api/v1/inventory/stock | All stock |
| GET | /api/v1/inventory/stock/{productId} | Product stock |
| POST | /api/v1/inventory/opening-stock | Opening stock |
| POST | /api/v1/inventory/stock-in | Add stock |
| POST | /api/v1/inventory/stock-out | Remove stock |
| POST | /api/v1/inventory/adjustments | Stock adjustment |
| POST | /api/v1/inventory/transfers | Create stock transfer |
| GET | /api/v1/inventory/transfers | Transfer list |
| GET | /api/v1/inventory/transfers/{id} | Transfer details |
| POST | /api/v1/inventory/transfers/{id}/dispatch | Dispatch stock |
| POST | /api/v1/inventory/transfers/{id}/receive | Receive stock |
| POST | /api/v1/inventory/transfers/{id}/cancel | Cancel eligible transfer |
| GET | /api/v1/inventory/low-stock | Low-stock products |
| GET | /api/v1/inventory/history | Stock history |
| GET | /api/v1/inventory/batches | Product batches |
| GET | /api/v1/inventory/expiring-stock | Expiring stock |
| GET | /api/v1/inventory/expired-stock | Expired stock |
| GET | /api/v1/inventory/damaged-stock | Damaged stock |
| POST | /api/v1/inventory/damaged-stock | Record damaged stock |

## 6. Billing Service (8086)
| Method | Endpoint | Description |
|---|---|---|
| POST | /api/v1/invoices/preview | Calculate GST and total |
| POST | /api/v1/invoices | Create invoice |
| GET | /api/v1/invoices | All invoices |
| GET | /api/v1/invoices/{id} | Invoice details |
| GET | /api/v1/invoices/{id}/status | Invoice status |
| GET | /api/v1/invoices/{id}/pdf | Download invoice PDF |
| GET | /api/v1/invoices/{id}/receipt | POS receipt |
| POST | /api/v1/invoices/{id}/cancel | Cancel eligible invoice |
| GET | /api/v1/invoices/search | Search invoice |
| POST | /api/v1/invoices/{id}/send | Send invoice |
| POST | /api/v1/sales-returns | Create sales return |
| GET | /api/v1/sales-returns | All sales returns |
| GET | /api/v1/sales-returns/{id} | Return details |
| GET | /api/v1/credit-notes | All credit notes |
| GET | /api/v1/credit-notes/{id} | Credit note details |
| GET | /api/v1/credit-notes/{id}/pdf | Download credit note |

## 7. Customer Service (8087)
| Method | Endpoint | Description |
|---|---|---|
| POST | /api/v1/customers | Add customer |
| GET | /api/v1/customers | All customers |
| GET | /api/v1/customers/{id} | Customer details |
| PUT | /api/v1/customers/{id} | Update customer |
| DELETE | /api/v1/customers/{id} | Archive customer |
| GET | /api/v1/customers/search | Search customer |
| GET | /api/v1/customers/{id}/ledger | Customer ledger |
| GET | /api/v1/customers/{id}/purchases | Purchase history |
| GET | /api/v1/customers/{id}/payments | Payment history |
| GET | /api/v1/customers/{id}/outstanding | Outstanding amount |
| PUT | /api/v1/customers/{id}/credit-limit | Update credit limit |
| GET | /api/v1/customers/outstanding | Outstanding customers |
| GET | /api/v1/customers/{id}/statement | Customer statement |

## 8. Supplier Service (8088)
| Method | Endpoint | Description |
|---|---|---|
| POST | /api/v1/suppliers | Add supplier |
| GET | /api/v1/suppliers | All suppliers |
| GET | /api/v1/suppliers/{id} | Supplier details |
| PUT | /api/v1/suppliers/{id} | Update supplier |
| DELETE | /api/v1/suppliers/{id} | Archive supplier |
| GET | /api/v1/suppliers/search | Search supplier |
| GET | /api/v1/suppliers/{id}/ledger | Supplier ledger |
| GET | /api/v1/suppliers/{id}/purchases | Purchase history |
| GET | /api/v1/suppliers/{id}/payments | Payment history |
| GET | /api/v1/suppliers/{id}/outstanding | Outstanding balance |
| GET | /api/v1/suppliers/outstanding | All outstanding suppliers |
| GET | /api/v1/suppliers/{id}/statement | Supplier statement |

## 9. Purchase Service (8089)
| Method | Endpoint | Description |
|---|---|---|
| POST | /api/v1/purchase-orders | Create purchase order |
| GET | /api/v1/purchase-orders | All purchase orders |
| GET | /api/v1/purchase-orders/{id} | Purchase order details |
| PUT | /api/v1/purchase-orders/{id} | Update draft order |
| POST | /api/v1/purchase-orders/{id}/approve | Approve order |
| POST | /api/v1/purchase-orders/{id}/cancel | Cancel order |
| POST | /api/v1/purchases | Create purchase invoice |
| GET | /api/v1/purchases | All purchases |
| GET | /api/v1/purchases/{id} | Purchase details |
| POST | /api/v1/purchases/{id}/receive | Receive goods |
| GET | /api/v1/purchases/{id}/pdf | Purchase document |
| POST | /api/v1/purchase-returns | Create purchase return |
| GET | /api/v1/purchase-returns | All purchase returns |
| GET | /api/v1/purchase-returns/{id} | Purchase return details |

## 10. Payment Service (8090)
| Method | Endpoint | Description |
|---|---|---|
| POST | /api/v1/payments | Initiate or record payment |
| GET | /api/v1/payments | All payments |
| GET | /api/v1/payments/{id} | Payment details |
| GET | /api/v1/payments/{id}/status | Payment status inquiry |
| GET | /api/v1/payments/invoice/{invoiceId} | Invoice payments |
| POST | /api/v1/payments/{id}/cancel | Cancel eligible payment |
| GET | /api/v1/payments/methods | Payment methods |
| POST | /api/v1/payments/{id}/refunds | Initiate refund |
| GET | /api/v1/refunds | All refunds |
| GET | /api/v1/refunds/{id} | Refund details |
| GET | /api/v1/refunds/{id}/status | Refund status |
| GET | /api/v1/payments/reconciliation | Reconciliation report |
| POST | /api/v1/payments/reconciliation/jobs | Start reconciliation |
| GET | /api/v1/payments/reconciliation/jobs/{id} | Reconciliation status |
| GET | /api/v1/payments/settlements | Settlement list |
| GET | /api/v1/payments/settlements/{id} | Settlement details |
| GET | /api/v1/settings/payment | Payment settings |
| PUT | /api/v1/settings/payment | Update payment settings |

## 11. Expense Service (8091)
| Method | Endpoint | Description |
|---|---|---|
| POST | /api/v1/expenses | Add expense |
| GET | /api/v1/expenses | All expenses |
| GET | /api/v1/expenses/{id} | Expense details |
| PUT | /api/v1/expenses/{id} | Update draft expense |
| DELETE | /api/v1/expenses/{id} | Delete draft expense |
| POST | /api/v1/expenses/{id}/approve | Approve expense |
| POST | /api/v1/expenses/{id}/reject | Reject expense |
| POST | /api/v1/expenses/{id}/attachments | Upload receipt |
| POST | /api/v1/expense-categories | Create expense category |
| GET | /api/v1/expense-categories | All expense categories |
| PUT | /api/v1/expense-categories/{id} | Update category |
| DELETE | /api/v1/expense-categories/{id} | Archive category |

## 12. Report Service (8092)
| Method | Endpoint | Description |
|---|---|---|
| GET | /api/v1/dashboard/summary | Dashboard summary |
| GET | /api/v1/dashboard/sales-chart | Sales chart |
| GET | /api/v1/dashboard/recent-transactions | Recent transactions |
| GET | /api/v1/dashboard/top-products | Top-selling products |
| GET | /api/v1/dashboard/stock-alerts | Stock alerts |
| GET | /api/v1/dashboard/revenue-summary | Revenue summary |
| GET | /api/v1/reports/sales | Sales report |
| GET | /api/v1/reports/purchases | Purchase report |
| GET | /api/v1/reports/inventory | Inventory report |
| GET | /api/v1/reports/profit-loss | Profit and loss |
| GET | /api/v1/reports/gst | GST report |
| GET | /api/v1/reports/gst/hsn-summary | HSN summary |
| GET | /api/v1/reports/payments | Payment report |
| GET | /api/v1/reports/expenses | Expense report |
| GET | /api/v1/reports/customer-outstanding | Customer outstanding |
| GET | /api/v1/reports/supplier-outstanding | Supplier outstanding |
| GET | /api/v1/reports/shop-performance | Shop performance |
| GET | /api/v1/reports/sales-returns | Sales return report |
| GET | /api/v1/reports/{type}/export | Export CSV or PDF |

## 13. Subscription Service (8093)
| Method | Endpoint | Description |
|---|---|---|
| GET | /api/v1/subscriptions/plans | All pricing plans |
| GET | /api/v1/subscriptions/plans/{id} | Plan details |
| GET | /api/v1/subscriptions/current | Current subscription |
| POST | /api/v1/subscriptions/trial | Start free trial |
| POST | /api/v1/subscriptions/checkout | Purchase subscription |
| POST | /api/v1/subscriptions/upgrade | Upgrade plan |
| POST | /api/v1/subscriptions/downgrade | Downgrade plan |
| POST | /api/v1/subscriptions/renew | Renew subscription |
| POST | /api/v1/subscriptions/cancel | Cancel renewal |
| GET | /api/v1/subscriptions/history | Subscription history |
| GET | /api/v1/subscriptions/payments | Subscription payments |
| GET | /api/v1/subscriptions/usage | Plan usage |
| GET | /api/v1/subscriptions/features | Available features |

## 14. Notification Service (8094)
| Method | Endpoint | Description |
|---|---|---|
| GET | /api/v1/notifications | All notifications |
| GET | /api/v1/notifications/{id} | Notification details |
| GET | /api/v1/notifications/unread-count | Unread count |
| PATCH | /api/v1/notifications/{id}/read | Mark as read |
| PATCH | /api/v1/notifications/read-all | Mark all as read |
| GET | /api/v1/settings/notifications | Notification settings |
| PUT | /api/v1/settings/notifications | Update settings |
| GET | /api/v1/notifications/templates | Notification templates |
| PUT | /api/v1/notifications/templates/{id} | Update template |

## 15. Audit Service (8095)
| Method | Endpoint | Description |
|---|---|---|
| GET | /api/v1/audit/logs | All authorized audit logs |
| GET | /api/v1/audit/logs/{id} | Audit details |
| GET | /api/v1/audit/user-activity | User activity |
| GET | /api/v1/audit/login-history | Login history |
| GET | /api/v1/audit/security-events | Security events |
| GET | /api/v1/audit/transactions | Transaction activity |
| GET | /api/v1/audit/export | Export audit logs |

## 16. Internal endpoints (backend-to-backend only; never routed by the public gateway)
| Service | Method | Endpoint |
|---|---|---|
| Auth | POST | /internal/v1/auth/accounts |
| Auth | POST | /internal/v1/auth/accounts/{id}/revoke-sessions |
| Tenant | POST | /internal/v1/tenants |
| Tenant | GET | /internal/v1/tenants/{id}/status |
| Tenant | GET | /internal/v1/shops/{id} |
| User | POST | /internal/v1/users/access/validate |
| Product | POST | /internal/v1/products/batch |
| Inventory | POST | /internal/v1/inventory/reserve |
| Inventory | POST | /internal/v1/inventory/commit |
| Inventory | POST | /internal/v1/inventory/release |
| Inventory | GET | /internal/v1/inventory/reservations/{id} |
| Inventory | POST | /internal/v1/inventory/purchase-stock-in |
| Billing | GET | /internal/v1/invoices/{id} |
| Billing | GET | /internal/v1/invoices/{id}/outstanding |
| Customer | POST | /internal/v1/customers/credit/validate |
| Supplier | GET | /internal/v1/suppliers/{id} |
| Payment | POST | /internal/v1/payments/initiate |
| Payment | GET | /internal/v1/payments/{id}/status |
| Payment | POST | /internal/v1/payments/refund |
| Subscription | POST | /internal/v1/subscriptions/validate-feature |
| Subscription | POST | /internal/v1/subscriptions/validate-limit |
| Notification | POST | /internal/v1/notifications/send |
| Audit | POST | /internal/v1/audit/events |

Protect with service-to-service authentication, authorization and private networking.

## 17. Payment webhooks (called by providers, not the frontend)
POST /webhooks/v1/payments/{provider}, /webhooks/v1/refunds/{provider}, /webhooks/v1/settlements/{provider}, /webhooks/v1/notifications/{provider}.
Verify provider signatures, timestamps where supported, event IDs and duplicate callbacks.

## 18. Infrastructure / monitoring
Gateway GET /actuator/health; Eureka GET /eureka/apps, /eureka/apps/{application}; Config GET /{application}/{profile}, /{application}/{profile}/{label}.
Every service: /actuator/health, /actuator/health/liveness, /actuator/health/readiness, /actuator/info, /actuator/metrics, /actuator/prometheus, /v3/api-docs, /swagger-ui/index.html (restrict in production).

## 20. Common request headers
Authorization: Bearer <JWT_ACCESS_TOKEN>; Content-Type: application/json; X-Request-Id: <UUID>; Idempotency-Key: <UUID>
(Idempotency keys for applicable payment, billing, refund and stock-changing requests. Login/registration need no token.)

## 21. Common response structure
Success: { "success": true, "message": "...", "data": {}, "requestId": "REQ-10001", "timestamp": "2026-12-12T08:30:00Z" }
Error: { "success": false, "message": "Product not found", "errorCode": "PRODUCT_NOT_FOUND", "data": null, "requestId": "...", "timestamp": "..." }
Paging: GET /api/v1/products?page=0&size=20&sort=createdAt,desc
Filters: GET /api/v1/reports/sales?shopId=1001&fromDate=2026-12-01&toDate=2026-12-31

## 22. Implementation instructions (from the user)
Implement the complete backend using all the service names and endpoints above (Java 21, Spring Boot, Gateway, Eureka, Config,
Security, JWT, MySQL, Kafka, Redis, OpenFeign, Resilience4j, Flyway, Maven). Every endpoint: controller, service interface + impl,
repository, entity, request/response DTOs, mapper, validation, exception handling, role-based authorization, tenant isolation,
shop-level authorization, migration, Swagger docs, Postman examples, unit + integration tests.
**Maintain the exact endpoint names and HTTP methods.**
Create API_CONTRACT.md and a consolidated SmartBill.postman_collection.json covering all frontend and internal APIs.
Implement services one by one; run Maven builds and tests, fix errors, update DEVELOPMENT_PLAN.md.
No frontend code. No placeholder business logic or hardcoded credentials.
The user's note: this is a proposed catalog (design contracts), not yet implemented or tested endpoints. Counts given: 226 frontend endpoints, 23 internal, 4 webhooks, 18 applications.
