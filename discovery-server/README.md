# discovery-server

Eureka service registry on port **8761**. Every SmartBill service registers here, and the gateway
resolves `lb://<service>` routes through it.

- Protected with HTTP Basic: `EUREKA_USERNAME` / `EUREKA_PASSWORD`, which have no defaults, so the
  server will not start without them. Clients use
  `http://${EUREKA_USERNAME}:${EUREKA_PASSWORD}@${EUREKA_HOST}:8761/eureka/`.
- CSRF is disabled only for `/eureka/**`, because clients send PUT and DELETE heartbeats.
- `/actuator/health` and `/actuator/info` are public, for probes.
- Standalone mode: the server does not register with itself. Self-preservation is on by default
  (`EUREKA_SELF_PRESERVATION=false` turns it off for local development).

```bash
EUREKA_USERNAME=dev EUREKA_PASSWORD=dev-secret ../mvnw spring-boot:run
docker build -f discovery-server/Dockerfile -t smartbill/discovery-server:local ..   # from the repo root
```

Tests: a context-load test, plus checks that health is public and the registry needs credentials.
