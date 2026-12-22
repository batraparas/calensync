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
- [x] **PR #3 (`feat/phase2-ingestion-cache-ci`)** — `SourceConnector` SPI, `DeltaSyncService` (ETag 304 + SHA-256 skip + lock + DLQ), constant-time `HmacSignatureVerifier`, `TieredCalendarCacheAdapter` (L1/L2 promotion + write-through), `InMemoryOutboxEventPublisher`, GitHub Actions CI (`.github/workflows/ci.yml`). Total: **22/22 tests passing**.

## Active Work
- [/] Opening & merging **PR #3 (`feat/phase2-ingestion-cache-ci`)**.

## Upcoming Milestones
- [ ] **PR #4 (`feat/phase3-docs-observability-k8s`)** — Grafana dashboard JSON, Helm/Kustomize deployment manifests, ADRs (`docs/adr/`), k6 load-test benchmark script, README polish, final full verification (`mvnw -B verify`).
- [ ] **Final Verification** — Full end-to-end test suite across all modules + README benchmark summary.
