# ADR-002: Versioned Cache Keys over Global FLUSHALL

- **Status:** Accepted
- **Date:** 2026-12-23

## Context
When a new calendar revision is ingested or a rolling deploy runs, clearing the entire L1/L2 cache with `FLUSHALL` triggers thundering-herd spikes against PostgreSQL and breaks point-in-time queries for in-flight requests.

## Decision
Embed the immutable revision hash directly into every cache key:

`calensync:{tenant}:{dataset}:{versionHash}:{date}`

Paired with **single-flight locking** per key in `CalendarQueryService`, old and new revisions coexist safely until TTL eviction.

## Consequences
- Zero global cache flushes during ingestion or rolling deploys.
- Safe instant rollbacks by switching the active revision pointer.
- Predictable memory footprint bounded by Caffeine `maximumSize` and Redis TTL.
