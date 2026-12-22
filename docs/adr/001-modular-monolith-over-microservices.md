# ADR-001: Modular Monolith over Microservices

- **Status:** Accepted
- **Date:** 2026-12-23

## Context
CalenSync needs clear separation between deterministic calendar math, ingestion pipelines, REST read endpoints, MCP tooling, and persistence/caching adapters. Early decomposition into separate network microservices would add deployment overhead, distributed transaction complexity, and serialization latency on a hot path targeting sub-millisecond reads.

## Decision
Build CalenSync as a **Maven multi-module hexagonal monolith** (`domain`, `application`, `ingestion`, `read-api`, `mcp-gateway`, `infrastructure`, `app`). Compile-time module dependencies plus **ArchUnit** tests guarantee strict isolation without network hops.

## Consequences
- Zero inter-service serialization overhead on calendar lookups.
- Simple single-artifact deployment (`calensync-app`) and local `docker compose up`.
- Any module (e.g., `ingestion` or `mcp-gateway`) can be extracted into its own service later because boundaries already communicate through ports.
