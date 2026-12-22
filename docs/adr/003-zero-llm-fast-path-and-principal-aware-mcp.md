# ADR-003: Zero-LLM Fast Path & Principal-Aware MCP Tools

- **Status:** Accepted
- **Date:** 2026-12-23

## Context
Banking value dates, cut-off times, and SLA windows require 100% deterministic accuracy. Allowing an LLM to compute dates risks hallucinations, higher latency, and unnecessary token costs. Additionally, accepting `tenantId` as an MCP tool argument creates a prompt-injection cross-tenant leak vector.

## Decision
- Execute all date, cut-off, corridor, and diff math strictly in pure Java (`CalendarEngine`).
- Expose curated read-only tools (`CalenSyncMcpTools`) where tenant identity comes exclusively from `PrincipalTenantSupplier` (backed by the authenticated security context—never prompt parameters).

## Consequences
- Deterministic answers with zero LLM token cost on the hot path.
- Strict multi-tenant isolation immune to prompt-injected tenant switching.
