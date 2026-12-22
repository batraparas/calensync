# CalenSync

> **Multi-tenant, hexagonal Reference-Data & Clearing Calendar Engine** that ingests external schedules incrementally, serves sub-millisecond deterministic lookups via L1/L2 versioned caching, and exposes safe, principal-aware read-only MCP tools so AI agents and support teams never hallucinate banking dates, cut-offs, or SLAs.

---

## Architecture Highlights

- **Hexagonal Modular Monolith:** Pure Java 21 domain core (`calensync-domain`) with zero Spring, JPA, Jackson, or HTTP dependencies—enforced at compile time by Maven module boundaries and verified by **ArchUnit** (`HexagonalArchitectureTest`).
- **Tiered Versioned Caching (L1 Caffeine + L2 Ready):** Keys shaped as `calensync:{tenant}:{dataset}:{versionHash}:{date}` eliminate risky `FLUSHALL` invalidations during rolling deploys, with **single-flight stampede protection** in `CalendarQueryService`.
- **Incremental Delta Ingestion:** Pluggable `SourceConnector` SPI with `ETag` / `If-None-Match` (`304 Not Modified`), payload **SHA-256** skip checks, distributed locking (`IngestionLockPort`), constant-time **HMAC-SHA256** webhook verification, **Transactional Outbox**, and **DLQ** routing.
- **Zero-LLM Fast Path & Principal-Aware MCP:** Deterministic Java math (`CalendarEngine`) for value dates, cut-offs, and diffs exposed through `CalenSyncMcpTools` where tenant identity comes strictly from `PrincipalTenantSupplier`—never prompt arguments.
- **REST API & Standards:** `ETag` / `If-None-Match` `304 Not Modified`, **RFC 7807 `ProblemDetail`** errors, and Java 21 Virtual Threads enabled.
- **Starter Packs Included:**
  - `calensync-app/src/main/resources/packs/banking-clearing.yaml` (`TARGET2-EUR`, `RBI-INR`, `FEDWIRE-USD`)
  - `calensync-app/src/main/resources/packs/enterprise-sla.yaml` (`EU-SUPPORT`, `APAC-SUPPORT`)

---

## Module Layout

| Module | Responsibility |
| :--- | :--- |
| `calensync-domain` | Pure Java 21 domain models, deterministic calendar/cut-off math, and port interfaces |
| `calensync-application` | Use-case orchestration (`CalendarQueryService`) and single-flight versioned cache-aside |
| `calensync-ingestion` | `SourceConnector` SPI, `DeltaSyncService`, `HmacSignatureVerifier`, lock & DLQ ports |
| `calensync-read-api` | REST API (`CalendarReadController`), ETag responses, RFC 7807 `ProblemDetail` |
| `calensync-mcp-gateway` | Principal-aware read-only MCP tool facade (`CalenSyncMcpTools`) |
| `calensync-infrastructure` | Flyway `V1__initial_schema.sql`, Caffeine L1 & Tiered L1/L2 cache, Outbox adapter |
| `calensync-app` | Executable Spring Boot runner, starter packs, ArchUnit & MockMvc integration tests |

---

## Quick Start

```bash
# Run the full build and test suite (no global Maven required)
./mvnw -B verify

# On Windows PowerShell
.\mvnw.cmd -B verify

# Optional: start PostgreSQL 16 & Redis 7 locally
docker compose up -d
```

### Sample Endpoints

```bash
# Day status (returns ETag, supports If-None-Match -> 304 Not Modified)
curl -i -H "X-Tenant-Id: default" http://localhost:8080/api/v1/calendars/TARGET2-EUR/days/2026-12-25

# Cross-border corridor value date (EUR -> INR, T+1, after Christmas Eve half-day cut-off)
curl "http://localhost:8080/api/v1/corridors/value-date?source=TARGET2-EUR&target=RBI-INR&settlementDays=1&zoneId=Europe/Berlin&cutOffTime=15:00&submittedAt=2026-12-24T12:00:00Z"
```

---

## Observability, Performance & Deployment

- **CI:** `.github/workflows/ci.yml` (Temurin Java 21, `./mvnw -B verify`)
- **Grafana Dashboard:** `observability/grafana-calensync-dashboard.json`
- **k6 Load Test:** `perf/calensync-loadtest.js`
- **Kubernetes / ArgoCD Kustomize:** `deploy/k8s/`
- **ADRs:** `docs/adr/001-*.md`, `002-*.md`, `003-*.md`

---

## Delivered Milestones

- [x] **Step 0:** Public repo scaffold, Maven multi-module layout, `docker-compose.yml`
- [x] **PR #1:** Pure Java 21 domain core, outbound ports, Maven Wrapper, JUnit 5 tests (10/10)
- [x] **PR #2:** Application service, Caffeine L1 cache, Flyway SQL schema, starter packs, REST API (`ETag`/`ProblemDetail`), MCP tools, ArchUnit + MockMvc tests (16/16)
- [x] **PR #3:** `SourceConnector` SPI, delta-sync (`ETag`/SHA-256), HMAC-SHA256 verifier, L1/L2 tiered cache, Outbox, DLQ, GitHub Actions CI (22/22)
- [x] **PR #4:** ADRs (`docs/adr/`), Grafana dashboard JSON, k6 load-test script, Kustomize manifests, final `mvnw -B verify`

---

## Note on Live Runtime Extensions
This repository includes the full Flyway PostgreSQL schema, `docker-compose.yml`, and tiered L1/L2 cache adapter interfaces ready for live PostgreSQL 16 + Redis 7 + Spring Security OAuth2 JWT + Testcontainers wiring once Docker is available on the host.

## License

MIT
