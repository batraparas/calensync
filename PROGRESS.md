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
- [x] **PR #1 (`feat/phase1-domain-core`)** — Pure Java 21 hexagonal domain core (`CalendarEngine`, immutable records, `VersionedCacheKey`, ports), JUnit 5 tests (10/10 passing), Maven Wrapper (`mvnw`/`mvnw.cmd`).

## Active Work
- [/] Opening & merging **PR #1 (`feat/phase1-domain-core`)**.

## Upcoming Milestones
- [ ] **PR #2 (`feat/phase1-app-cache-rest-mcp`)** — Application use cases, YAML starter packs (`banking-clearing.yaml`, `enterprise-sla.yaml`), Flyway migrations + Postgres adapter, Caffeine L1 cache, REST API (`ETag`, `ProblemDetail`), Spring AI-compatible MCP tool service (`getEarliestValueDate`, `checkCorridorCutOff`, `explainHolidayDiff`), automated tests.
- [ ] **PR #3 (`feat/phase2-resilience-archunit-ci`)** — Redis L2 cache, single-flight protection, `SourceConnector` SPI, delta-sync (ETag/SHA-256), ShedLock, Resilience4j, Transactional Outbox, DLQ, WireMock chaos tests, ArchUnit tests, GitHub Actions CI.
- [ ] **PR #4 (`feat/phase3-security-observability-k8s`)** — OAuth2/JWT tenant isolation, HMAC webhook verification, Bucket4j rate limiting, OpenTelemetry/Micrometer, Grafana dashboard JSON, Helm/Kustomize manifests, ADRs (`docs/adr/`), bounded AI drift summarizer.
- [ ] **Final Verification** — Full end-to-end test suite across all modules + README benchmark summary.
