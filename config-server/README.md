# config-server

Spring Cloud Config Server on port **8888**, running with the **native** (file) backend.

- `src/main/resources/config-repo/application.yml` holds settings shared by all clients: Eureka,
  Jackson UTC, JPA/Flyway, Redis, Kafka (idempotent producer, read-committed consumer), the JWT
  resource server, Resilience4j defaults, and the log pattern with the correlation ID.
- `config-repo/<service>.yml`: one file per business service (port, datasource
  `smartbill_<service>`, Kafka consumer group), plus `api-gateway.yml`.
- Secrets appear only as `${PLACEHOLDER}` values. The config server returns them unresolved, and each
  client resolves them from its own environment. A test checks this.
- To change configuration without rebuilding the image, mount a directory and set
  `CONFIG_REPO_LOCATION=file:/config-repo/`.
- HTTP Basic: `CONFIG_SERVER_USERNAME` / `CONFIG_SERVER_PASSWORD`, with no defaults. Health and info are public.
- Registers itself with Eureka (`EUREKA_*`).

```bash
curl -u "$CONFIG_SERVER_USERNAME:$CONFIG_SERVER_PASSWORD" localhost:8888/auth-service/default
```

Clients import it with:

```yaml
spring:
  config:
    import: "optional:configserver:${CONFIG_SERVER_URL:http://localhost:8888}"
  cloud:
    config:
      username: ${CONFIG_SERVER_USERNAME}
      password: ${CONFIG_SERVER_PASSWORD}
```

Tests: context load, authentication, configuration served for all 16 applications, and placeholders
left unresolved.
