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
- [x] **PR #2 (`feat/phase1-app-cache-rest-mcp`)** — `CalendarQueryService` (single-flight + versioned cache-aside), Caffeine L1 cache adapter, Flyway `V1__initial_schema.sql`, starter packs (`banking-clearing.yaml`, `enterprise-sla.yaml`), REST API (`ETag`/304 + RFC 7807 `ProblemDetail`), principal-aware `CalenSyncMcpTools`, ArchUnit hexagonal tests (2/2), MockMvc integration tests (4/4). Total: **16/16 tests passing**.

## Active Work
- [/] Opening & merging **PR #2 (`feat/phase1-app-cache-rest-mcp`)**.

## Upcoming Milestones
- [ ] **PR #3 (`feat/phase2-resilience-archunit-ci`)** — `SourceConnector` SPI, delta-sync (ETag/SHA-256), Redis L2 cache adapter interface, Resilience4j, Transactional Outbox, DLQ, WireMock chaos tests, GitHub Actions CI workflow.
- [ ] **PR #4 (`feat/phase3-security-observability-k8s`)** — OAuth2/JWT tenant isolation, HMAC webhook verification, Bucket4j rate limiting, OpenTelemetry/Micrometer, Grafana dashboard JSON, Helm/Kustomize manifests, ADRs (`docs/adr/`), bounded AI drift summarizer.
- [ ] **Final Verification** — Full end-to-end test suite across all modules + README benchmark summary.
