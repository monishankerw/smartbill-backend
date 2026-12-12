# SmartBill Backend

Multi-tenant SaaS for Indian grocery and retail shops: billing, inventory, purchases, payments and
reports. It is a Maven multi-module Spring Boot microservices system. The Angular client lives in
`../smartbill-ui`.

**Status:** Phases 1–2 are done: the shared library and the infrastructure services. Business services
start in Phase 3. See [DEVELOPMENT_PLAN.md](DEVELOPMENT_PLAN.md).

## Stack

| | Version |
|---|---|
| Java | 21 (bytecode target; builds on 21+) |
| Spring Boot | 3.5.16 |
| Spring Cloud | 2025.0.3 |
| Maven | 3.9.16 via `./mvnw` |
| MySQL | 8.4.13 |
| Redis | 8.12.2 |
| Kafka | 4.3.2 (KRaft) |

## Modules

| Module | Port | Purpose |
|---|---|---|
| [common-library](common-library/README.md) | – | Shared technical code: base entities, API envelope, errors, correlation ID, tenant context, money and time utilities |
| [discovery-server](discovery-server/README.md) | 8761 | Eureka registry (HTTP Basic) |
| [config-server](config-server/README.md) | 8888 | Spring Cloud Config, native backend, one file per service |
| [api-gateway](api-gateway/README.md) | 8080 | Reactive gateway: routes, JWT validation, CORS, Redis rate limiting |

Planned business services and their ports: auth 8081, tenant 8082, user 8083, product 8084,
inventory 8085, billing 8086, customer 8087, supplier 8088, purchase 8089, payment 8090, expense 8091,
report 8092, subscription 8093, notification 8094, audit 8095.

## Build and test

```bash
./mvnw verify
```

## Run locally

Everything in Docker (requires Docker Desktop or Docker Engine with Compose v2):

```bash
cp .env.example .env        # replace every CHANGE_ME value
docker compose up -d --build
docker compose ps
```

Infrastructure in Docker and the Spring apps from source (handy while developing):

```bash
docker compose up -d mysql redis kafka
set -a; source .env; set +a
./mvnw -pl discovery-server spring-boot:run
./mvnw -pl config-server spring-boot:run      # in a second terminal
./mvnw -pl api-gateway spring-boot:run        # in a third terminal
```

Checks:

```bash
curl -s localhost:8080/actuator/health                              # {"status":"UP"}
curl -s -u "$EUREKA_USERNAME:$EUREKA_PASSWORD" localhost:8761/eureka/apps
curl -s -u "$CONFIG_SERVER_USERNAME:$CONFIG_SERVER_PASSWORD" localhost:8888/billing-service/default
curl -si localhost:8080/api/v1/products                             # 401 JSON until Phase 3 issues tokens
```

## Conventions

- APIs live under `/api/v1/`. Responses use `ApiResponse<T>`; lists use `PaginatedResponse<T>`
  (`items,total,page,size`, zero-based `page`).
- Money is `BigDecimal` with two decimals and HALF_UP rounding (`MoneyUtils`). Never use `double`.
- Timestamps are UTC `Instant`s. A shop's zone (Asia/Kolkata) is only applied for day boundaries and display.
- The tenant ID comes only from the verified JWT `tenant_id` claim. A client-sent `X-Tenant-Id` is
  stripped at the gateway and ignored by services.
- Each service has its own database (`smartbill_<service>`) and its own DB user.
- No credentials in the repository: everything comes from environment variables (`.env.example` lists them).
