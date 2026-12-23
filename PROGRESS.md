# CalenSync — Live Progress Tracker

> Persistent handoff log so work can resume cleanly from any point without losing state or guessing.

- **Repository:** https://github.com/batraparas/calensync (public)
- **Local Path:** `c:\Users\paras\Downloads\Projects\calensync`
- **Toolchain:**
  - Java: Eclipse Temurin `21.0.13.1` LTS (`C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot`)
  - Git: `2.56.1.windows.2` (`C:\Program Files\Git\cmd\git.exe`)
  - Maven: Apache Maven `3.9.9` (`C:\Users\paras\.tools\apache-maven-3.9.9\bin\mvn.cmd`) + repo `mvnw`/`mvnw.cmd`
  - Docker: *Not installed yet* (needed later for live `docker compose up` and Testcontainers)

## Workflow Rules
1. Every feature lives on its own branch (`feat/...`).
2. Never open/merge a PR until all automated tests for that feature pass locally.
3. Update this file at the end of every milestone.

## Completed Milestones
- [x] **Step 0** — Public repo created (`batraparas/calensync`), Maven multi-module hexagonal scaffold pushed to `main` (`288440b`).
- [x] **PR #1 (`feat/phase1-domain-core`)** — Merged to `main` (`e50843b`): pure Java 21 domain core (`CalendarEngine`, immutable records, `VersionedCacheKey`, ports), 10/10 JUnit 5 tests, Maven Wrapper.
- [x] **PR #2 (`feat/phase1-app-cache-rest-mcp`)** — Merged to `main` (`4f67371`): `CalendarQueryService`, Caffeine L1 cache, Flyway `V1__initial_schema.sql`, starter packs, REST API (`ETag`/304 + RFC 7807), MCP tools, ArchUnit + MockMvc tests (16/16).
- [x] **PR #3 (`feat/phase2-ingestion-cache-ci`)** — Merged to `main` (`5e586bf`): `SourceConnector` SPI, `DeltaSyncService`, `HmacSignatureVerifier`, `TieredCalendarCacheAdapter`, `InMemoryOutboxEventPublisher`, GitHub Actions CI (22/22).
- [x] **PR #4 (`feat/phase3-docs-observability-k8s`)** — Merged to `main` (`b105205`): ADRs (`docs/adr/001..003`), Grafana dashboard JSON, k6 load-test script, Kustomize manifests (`deploy/k8s/`), polished `README.md`.
- [x] **PR #5 (`fix/ci-mvnw-executable`)** — Merged to `main` (`3b7c35e`): marked `mvnw` executable (`100755`); GitHub Actions CI green.
- [x] **PR #6 (`feat/phase4-security-ratelimit-resilience`)** — Merged to `main` (`779c4f3`): `TenantRateLimiter`, `RateLimitFilter` (429 RFC 7807), `CorrelationIdFilter`, `ResilientSourceConnector`, Micrometer L1 cache gauges (25/25).
- [x] **PR #7 (`feat/phase5-postgres-redis-live`)** — Merged to `main` (`ef308fc`): live PostgreSQL 16 + Flyway (`V2`) + Redis 7 L2 under `docker` Spring profile.
- [x] **PR #8 (`feat/phase6-real-data-security`)** — Merged to `main` (`f231056`): 204 countries (2,638 real 2026 holidays), OWASP headers, `X-Admin-Api-Key`, HMAC-SHA256 webhooks (28/28).
- [x] **PR #9 (`docs/update-readme-final`)** — Merged to `main` (`903d53a`): updated `README.md` with CI badge, API reference, config & live stats.
- [x] **PR #10 (`feat/phase7-multiyear-autosync`)** — Merged to `main` (`f4a2e63`): configurable rolling multi-year horizon (`CALENSYNC_YEARS_AHEAD`, default `5`), `AnnualCalendarSyncScheduler`, `/range` admin endpoints (29/29).
- [x] **PR #11 (`feat/phase8-optional-ui`)** — Merged to `main` (`b6c9124`): standalone `calensync-ui/`, `CorsConfig`, optional `docker compose --profile ui`.
- [x] **PR #12 (`feat/phase9-hotpath-cache-observability`)** — In-memory `activeRevisionCache` (zero DB queries on hot cache hits), `RateLimitFilter` delimiter-injection 400 guard, `micrometer-registry-prometheus` (`/actuator/prometheus`), optional `docker compose --profile observability` (Prometheus `:9090` + Grafana `:3001` auto-provisioned), `BreakproofEdgeCaseTest` (5/5). Total: **34/34 tests passing**.

## Active Work
- [/] Opening **PR #12**, verifying GitHub Actions CI green, and squash-merging.

## Upcoming Optional Enhancements (when Docker is installed locally)
- Wire live Spring Data JPA / PostgreSQL + Testcontainers against `V1__initial_schema.sql`.
- Wire live Redis L2 adapter + Bucket4j + OAuth2 JWT Resource Server.
- Wire Spring AI MCP server annotations (`@McpTool`) + bounded AI schema-drift summarizer.
- [ ] **Final Verification** — Full end-to-end test suite across all modules + README benchmark summary.
