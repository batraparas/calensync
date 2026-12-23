# CalenSync

> **Multi-tenant, hexagonal Reference-Data & Clearing Calendar Engine** built with Java 21 & Spring Boot 3.4. It ingests real official public holidays for **204 countries** incrementally, serves deterministic lookups via **L1 (Caffeine) + L2 (Redis) versioned caching**, and exposes principal-aware read-only MCP tools so AI agents and services never hallucinate banking dates, cut-offs, or SLAs.

[![CalenSync CI](https://github.com/batraparas/calensync/actions/workflows/ci.yml/badge.svg)](https://github.com/batraparas/calensync/actions/workflows/ci.yml)

---

## Key Capabilities

- **Hexagonal Modular Monolith:** Pure Java 21 domain core (`calensync-domain`) with zero Spring, JPA, Jackson, or HTTP dependencies—enforced at compile time by Maven modules and verified by **ArchUnit** (`HexagonalArchitectureTest`).
- **Real Global Data (204 Countries):** Pluggable `NagerDateSourceConnector` + `CountrySyncService` fetches official public holidays for **204 countries** (`CC-*`, **2,638 real 2026 holiday entries** verified live in PostgreSQL 16 alongside seeded `TARGET2-EUR` and `RBI-INR` clearing calendars).
- **Incremental Delta Ingestion & Resilience:**
  - `SourceConnector` SPI with `ETag` / `If-None-Match` (`304 Not Modified`) and payload **SHA-256** skip checks (`SKIPPED_SAME_HASH`).
  - `ResilientSourceConnector` decorator with bounded retries and `CLOSED` / `OPEN` / `HALF_OPEN` circuit breaker.
  - Distributed locking (`IngestionLockPort`), **Transactional Outbox** (`InMemoryOutboxEventPublisher`), and **DLQ** routing (`DeadLetterQueuePort`).
- **Tiered Versioned Caching (L1 Caffeine + L2 Redis):** Keys formatted as `calensync:{tenant}:{dataset}:{versionHash}:{date}` eliminate risky `FLUSHALL` invalidations during rolling deploys, backed by **single-flight stampede protection** in `CalendarQueryService`.
- **Production Security & Governance:**
  - **OWASP Security Headers** (`SecurityHeadersFilter`): `nosniff`, `DENY`, `no-referrer`, `CSP`, `HSTS`, and `Cache-Control: no-store` on admin endpoints.
  - **Admin API Authentication** (`AdminAuthFilter`): constant-time `X-Admin-Api-Key` verification protecting `/api/v1/admin/**` (`401` RFC 7807 `ProblemDetail`).
  - **Webhook Signature Verification** (`WebhookController`): constant-time **HMAC-SHA256** (`X-CalenSync-Signature`).
  - **Per-Tenant Rate Limiting** (`TenantRateLimiter` + `RateLimitFilter`): token-bucket protection on `/api/v1/**` returning `429 Too Many Requests` (RFC 7807 `ProblemDetail` + `Retry-After`).
  - **Correlation IDs & Metrics:** `X-Correlation-Id` propagated into SLF4J MDC, plus Micrometer gauges (`calensync.cache.l1.hits`, `calensync.cache.l1.misses`).
- **Zero-LLM Fast Path & Principal-Aware MCP:** Pure deterministic Java math (`CalendarEngine`) exposed via `CalenSyncMcpTools`, where tenant identity comes strictly from `PrincipalTenantSupplier`—never prompt arguments.
- **Starter Packs Included:**
  - `calensync-app/src/main/resources/packs/banking-clearing.yaml` (`TARGET2-EUR`, `RBI-INR`, `FEDWIRE-USD`)
  - `calensync-app/src/main/resources/packs/enterprise-sla.yaml` (`EU-SUPPORT`, `APAC-SUPPORT`)

---

## Module Layout

| Module | Responsibility |
| :--- | :--- |
| `calensync-domain` | Pure Java 21 domain models, deterministic calendar/cut-off math, and port interfaces |
| `calensync-application` | Use-case orchestration (`CalendarQueryService`) and single-flight versioned cache-aside |
| `calensync-ingestion` | `SourceConnector` SPI, `NagerDateSourceConnector`, `CountrySyncService`, `DeltaSyncService`, `ResilientSourceConnector`, `HmacSignatureVerifier` |
| `calensync-read-api` | REST controllers, `ETag`/304, RFC 7807 `ProblemDetail`, `SecurityHeadersFilter`, `AdminAuthFilter`, `RateLimitFilter`, `CorrelationIdFilter`, `WebhookController` |
| `calensync-mcp-gateway` | Principal-aware read-only MCP tool facade (`CalenSyncMcpTools`) |
| `calensync-infrastructure` | PostgreSQL Flyway migrations (`V1`, `V2`), `JdbcCalendarRevisionRepository`, `CaffeineCalendarCacheAdapter`, `RedisCalendarCacheAdapter`, `TieredCalendarCacheAdapter`, Outbox |
| `calensync-app` | Executable Spring Boot runner (`default` & `docker` profiles), starter packs, ArchUnit & integration tests |

---

## Quick Start

### 1. Build & Verify (No Global Maven Required)

```bash
# Linux / macOS
./mvnw -B verify

# Windows PowerShell
.\mvnw.cmd -B verify
```

### 2. Run Locally (Zero External Dependencies — In-Memory + Caffeine L1)

```bash
java -jar calensync-app/target/calensync-app-0.1.0-SNAPSHOT.jar
```

### 3. Run Full Production-Like Stack (Live PostgreSQL 16 + Flyway + Redis 7 L2)

```bash
# Start PostgreSQL 16 and Redis 7
docker compose up -d

# Configure secrets (replace defaults in production)
export CALENSYNC_ADMIN_API_KEY="change-this-in-prod"
export CALENSYNC_WEBHOOK_SECRET="change-this-too"

# Boot with the docker profile (runs Flyway V1 & V2 automatically)
java -jar calensync-app/target/calensync-app-0.1.0-SNAPSHOT.jar --spring.profiles.active=docker
```

> On Windows PowerShell, set env vars with `$env:CALENSYNC_ADMIN_API_KEY = "..."`.

---

## API Reference

| Method & Path | Auth | Description |
| :--- | :--- | :--- |
| `GET /actuator/health` | Public | Liveness/readiness check |
| `GET /actuator/metrics/calensync.cache.l1.hits` | Public | Caffeine L1 cache hit gauge |
| `GET /api/v1/calendars/{datasetKey}/days/{date}` | `X-Tenant-Id` | Day status with `ETag` / `If-None-Match` (`304 Not Modified`) |
| `GET /api/v1/calendars/{datasetKey}/cut-off` | `X-Tenant-Id` | Cut-off check & next open cut-off instant |
| `GET /api/v1/corridors/value-date` | `X-Tenant-Id` | Deterministic cross-border `T+N` value-date calculation |
| `GET /api/v1/calendars/{datasetKey}/diff` | `X-Tenant-Id` | Holiday diff between two immutable versions |
| `POST /api/v1/admin/sync/countries/{code}?year=2026` | `X-Admin-Api-Key` | Delta-sync one country for a single year |
| `POST /api/v1/admin/sync/countries/{code}/range` | `X-Admin-Api-Key` | Delta-sync one country across rolling horizon (`startYear`, `yearsAhead`, default `5`) |
| `POST /api/v1/admin/sync/all-countries?year=2026` | `X-Admin-Api-Key` | Delta-sync all **204 countries** for a single year |
| `POST /api/v1/admin/sync/all-countries/range` | `X-Admin-Api-Key` | Delta-sync all **204 countries** across rolling horizon (`startYear`, `yearsAhead`, default `5`) |
| `GET /api/v1/admin/sync/stats` | `X-Admin-Api-Key` | Applied count, delta-skip ratio, DLQ count & `defaultYearsAhead` |
| `POST /api/v1/webhooks/calendars/{datasetKey}` | `X-CalenSync-Signature` | Inbound webhook verified via constant-time HMAC-SHA256 |

### Example Calls

```bash
# Sync all 204 countries' 2026 holidays into PostgreSQL
curl -X POST -H "X-Admin-Api-Key: dev-admin-key-change-me" \
  "http://localhost:8080/api/v1/admin/sync/all-countries?year=2026"

# Query real US Thanksgiving holiday
curl -i -H "X-Tenant-Id: default" \
  "http://localhost:8080/api/v1/calendars/CC-US/days/2026-11-26"

# Cross-border value date (EUR -> INR, T+1, after Christmas Eve half-day cut-off)
curl "http://localhost:8080/api/v1/corridors/value-date?source=TARGET2-EUR&target=RBI-INR&settlementDays=1&zoneId=Europe/Berlin&cutOffTime=15:00&submittedAt=2026-12-24T12:00:00Z"
```

---

## Observability, Performance & Deployment

- **CI:** `.github/workflows/ci.yml` (Temurin Java 21, `./mvnw -B verify`)
- **Grafana Dashboard:** `observability/grafana-calensync-dashboard.json`
- **k6 Load Test:** `perf/calensync-loadtest.js`
- **Kubernetes / ArgoCD Kustomize:** `deploy/k8s/`
- **ADRs:** `docs/adr/001-modular-monolith-over-microservices.md`, `002-versioned-cache-keys-over-flush-all.md`, `003-zero-llm-fast-path-and-principal-aware-mcp.md`

---

## Verified Status & Test Coverage

- **Local (`mvn -B verify`):** `BUILD SUCCESS` — **28/28 tests passed**, 7 JARs packaged (`domain`: 10, `ingestion`: 6, `read-api`: 1, `infrastructure`: 2, `app`: 9 including ArchUnit, MockMvc API, and Security/Webhook tests).
- **Live Docker Verification:** Flyway `V1` & `V2` applied on PostgreSQL 16.16; **206 revisions** and **2,638 real 2026 holiday entries** stored; Redis 7 L2 populated versioned keys; re-syncing `DE` returned `SKIPPED_SAME_HASH`.
- **Merged PR History:** PR #1 (Domain Core & Maven Wrapper) · PR #2 (App, L1 Cache, Flyway, REST, MCP & ArchUnit) · PR #3 (Ingestion SPI, Delta-Sync, HMAC, L1/L2 Cache, Outbox, DLQ & CI) · PR #4 (ADRs, Grafana, k6, Kustomize) · PR #5 (CI `mvnw` `+x` fix) · PR #6 (Rate Limiter, Correlation ID, Resilient Connector & Micrometer) · PR #7 (Live Postgres JDBC & Redis L2) · PR #8 (204 Countries, OWASP Headers, Admin Auth & Webhooks).

---

## Optional Standalone UI (`calensync-ui/`)

CalenSync ships an **optional, completely separate, zero-build developer UI** for visually querying APIs, triggering country syncs, testing HMAC webhooks, and exporting results as **JSON**, **CSV (Excel UTF-8 BOM)**, **Markdown**, **PDF (Print)**, or **cURL**.

```bash
# Opt in via Docker Compose profile (headless backend is unaffected by default)
docker compose --profile ui up -d
# Open http://localhost:3000
```

See [calensync-ui/README.md](calensync-ui/README.md) for details.

---

## Configuration Reference

| Env Variable | Default | Purpose |
| :--- | :--- | :--- |
| `POSTGRES_HOST` / `POSTGRES_PORT` / `POSTGRES_DB` | `localhost` / `5432` / `calensync` | PostgreSQL connection (`docker` profile) |
| `POSTGRES_USER` / `POSTGRES_PASSWORD` | `calensync` / `calensync_dev_password` | PostgreSQL credentials (`docker` profile) |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` | Redis L2 cache (`docker` profile) |
| `CALENSYNC_ADMIN_API_KEY` | `dev-admin-key-change-me` | Required `X-Admin-Api-Key` for `/api/v1/admin/**` |
| `CALENSYNC_WEBHOOK_SECRET` | `dev-webhook-secret-change-me` | HMAC-SHA256 signing secret for webhooks |
| `CALENSYNC_NAGER_BASE_URL` | `https://date.nager.at` | Upstream public-holiday API base URL |
| `CALENSYNC_YEARS_AHEAD` | `5` | Rolling multi-year horizon (`1`–`20`) |
| `CALENSYNC_AUTO_SYNC_ENABLED` | `true` | Enable/disable scheduled rolling sync |
| `CALENSYNC_AUTO_SYNC_CRON` | `0 0 0 1 1 *` | Cron schedule (default: **Jan 1st 00:00** every year) |
| `CALENSYNC_AUTO_SYNC_ZONE` | `UTC` | Timezone for scheduled sync |
| `CALENSYNC_AUTO_SYNC_TENANT` | `default` | Target tenant for scheduled sync |

---

## License

MIT
