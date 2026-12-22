# CalenSync

> **Multi-tenant, hexagonal Reference-Data & Clearing Calendar Engine** that ingests external schedules incrementally, serves sub-millisecond deterministic lookups via L1/L2 versioned caching, and exposes safe, OAuth2-protected MCP tools (Spring AI) so AI agents and support teams never hallucinate banking dates, cut-offs, or SLAs.

---

## Why CalenSync?

Cross-border payments, settlements, and enterprise ops depend on knowing whether a bank, clearing corridor, or region is open right now (holidays, half-days, cut-off times). Traditional microservices repeatedly poll databases or upstream APIs (high latency, inflated bills), while chatbots guess dates.

CalenSync solves this with:
- **Hexagonal Architecture (Ports & Adapters)** — pure Java 21 domain rules with zero Spring, JPA, or HTTP dependencies (enforced at compile time via Maven modules and verified with ArchUnit).
- **Modular Monolith** — clean module boundaries (`domain`, `application`, `ingestion`, `read-api`, `mcp-gateway`, `infrastructure`, `app`) instead of premature microservices.
- **Tiered Versioned Caching (L1 Caffeine + L2 Redis)** — keys shaped as `calensync:{tenant}:{dataset}:{versionHash}:{date}` eliminate risky `FLUSHALL` invalidations during rolling deploys.
- **Delta Ingestion & Resilience** — `SourceConnector` SPI with `ETag`/`If-None-Match`, payload SHA-256 skip checks, distributed locking, Resilience4j, Transactional Outbox, and DLQ.
- **Zero-LLM Fast Path + Spring AI MCP** — deterministic Java math for value dates and cut-offs exposed as read-only `@McpTool` endpoints with principal-aware tenant isolation.

---

## Module Layout

| Module | Responsibility |
| :--- | :--- |
| `calensync-domain` | Pure Java 21 domain models, deterministic calendar/cut-off math, and port interfaces |
| `calensync-application` | Use-case orchestration, YAML starter-pack loading, versioned cache-aside coordination |
| `calensync-ingestion` | `SourceConnector` SPI, REST/Webhook connectors, ETag/SHA-256 delta sync, locking, DLQ |
| `calensync-read-api` | REST API, ETag responses, RFC 7807 `ProblemDetail`, OAuth2 JWT + rate limiting |
| `calensync-mcp-gateway` | Spring AI MCP Server tools/resources with `SecurityContext`-derived tenant isolation |
| `calensync-infrastructure` | PostgreSQL + Flyway snapshots, Caffeine L1 + Redis L2 adapters, Outbox, metrics |
| `calensync-app` | Executable Spring Boot application, starter packs, ArchUnit & integration tests |

---

## Quick Start (Local)

```bash
# Start PostgreSQL 16 and Redis 7
docker compose up -d
```

> Requires **Java 21+** and **Docker** (for local Postgres/Redis and Testcontainers).

---

## Roadmap

- [x] **Step 0:** Public repo scaffold, Maven multi-module layout, `docker-compose.yml`
- [ ] **Phase 1 (MVP):** Pure domain core, Flyway/Postgres snapshots, Caffeine L1 cache, REST API, first Spring AI MCP tool (`getEarliestValueDate`), Testcontainers, benchmark
- [ ] **Phase 2 (Production Polish):** Redis L2 cache, Transactional Outbox, ShedLock, WireMock chaos ingestion, Resilience4j, ArchUnit tests, GitHub Actions CI
- [ ] **Phase 3 (Enterprise Differentiators):** OAuth2/JWT tenant isolation, HMAC webhooks, Bucket4j rate limits, Grafana dashboard, Helm/ArgoCD manifests, ADRs, bounded AI drift summarizer

---

## License

MIT
