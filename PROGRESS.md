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
- [x] **PR #4 (`feat/phase3-docs-observability-k8s`)** — ADRs (`docs/adr/001..003`), Grafana dashboard JSON, k6 load-test script, Kustomize manifests (`deploy/k8s/`), polished `README.md`, final `mvn -B verify` check.

## Active Work
- [/] Running final `mvn -B verify` (package + tests across all 8 modules), opening & merging **PR #4**.

## Upcoming Optional Enhancements (when Docker is installed locally)
- Wire live Spring Data JPA / PostgreSQL + Testcontainers against `V1__initial_schema.sql`.
- Wire live Redis L2 adapter + Bucket4j + OAuth2 JWT Resource Server.
- Wire Spring AI MCP server annotations (`@McpTool`) + bounded AI schema-drift summarizer.
- [ ] **Final Verification** — Full end-to-end test suite across all modules + README benchmark summary.
