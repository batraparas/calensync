package io.calensync.mcp;

import io.calensync.application.CalendarQueryService;
import io.calensync.domain.model.CalendarDiff;
import io.calensync.domain.model.CorridorDefinition;
import io.calensync.domain.model.CutOffCheckResult;
import io.calensync.domain.model.CutOffRule;
import io.calensync.domain.model.DatasetKey;
import io.calensync.domain.model.TenantId;
import io.calensync.domain.model.ValueDateResult;
import io.calensync.domain.model.VersionHash;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Objects;

/**
 * Spring AI MCP tool facade exposing zero-LLM deterministic calendar lookups and
 * compute-then-explain diff/drift summaries.
 * Tenant ID is strictly resolved via {@link PrincipalTenantSupplier}, never passed as a tool parameter.
 */
public class CalenSyncMcpTools {

    private final CalendarQueryService queryService;
    private final PrincipalTenantSupplier tenantSupplier;
    private final DeterministicDriftAndDiffSummarizer summarizer;

    public CalenSyncMcpTools(CalendarQueryService queryService, PrincipalTenantSupplier tenantSupplier) {
        this(queryService, tenantSupplier, new DeterministicDriftAndDiffSummarizer());
    }

    public CalenSyncMcpTools(
            CalendarQueryService queryService,
            PrincipalTenantSupplier tenantSupplier,
            DeterministicDriftAndDiffSummarizer summarizer
    ) {
        this.queryService = Objects.requireNonNull(queryService, "queryService must not be null");
        this.tenantSupplier = Objects.requireNonNull(tenantSupplier, "tenantSupplier must not be null");
        this.summarizer = Objects.requireNonNull(summarizer, "summarizer must not be null");
    }

    @Tool(description = "Calculate the earliest deterministic cross-border settlement value date respecting holidays, half-days, weekends, and corridor cut-offs.")
    public ValueDateResult getEarliestValueDate(
            @ToolParam(description = "Source clearing calendar key, e.g. TARGET2-EUR or CC-US") String sourceCalendar,
            @ToolParam(description = "Target clearing calendar key, e.g. RBI-INR or CC-DE") String targetCalendar,
            @ToolParam(description = "Settlement lag in business days (T+N), e.g. 0, 1, or 2") int settlementDays,
            @ToolParam(description = "IANA timezone ID for the corridor cut-off, e.g. Europe/Berlin") String zoneId,
            @ToolParam(description = "Corridor cut-off time in HH:mm format, e.g. 15:00") String cutOffTime,
            @ToolParam(description = "Optional ISO-8601 UTC submission timestamp; defaults to now") String submittedAtIso
    ) {
        TenantId tenant = tenantSupplier.currentTenant();
        CorridorDefinition corridor = new CorridorDefinition(
                sourceCalendar + "-" + targetCalendar,
                DatasetKey.of(sourceCalendar),
                DatasetKey.of(targetCalendar),
                settlementDays,
                CutOffRule.of(ZoneId.of(zoneId), LocalTime.parse(cutOffTime))
        );
        Instant submittedAt = submittedAtIso != null && !submittedAtIso.isBlank()
                ? Instant.parse(submittedAtIso)
                : Instant.now();
        return queryService.earliestValueDate(tenant, corridor, submittedAt);
    }

    @Tool(description = "Check whether a calendar or clearing corridor is currently open before cut-off and return the next open cut-off instant.")
    public CutOffCheckResult checkCorridorCutOff(
            @ToolParam(description = "Calendar dataset key, e.g. TARGET2-EUR or CC-US") String datasetKey,
            @ToolParam(description = "Optional ISO-8601 UTC timestamp to evaluate; defaults to now") String atIso
    ) {
        TenantId tenant = tenantSupplier.currentTenant();
        Instant at = atIso != null && !atIso.isBlank() ? Instant.parse(atIso) : Instant.now();
        return queryService.checkCutOff(tenant, DatasetKey.of(datasetKey), at);
    }

    @Tool(description = "Compute the exact deterministic diff (added, removed, modified holidays) between two immutable calendar versions.")
    public CalendarDiff explainHolidayDiff(
            @ToolParam(description = "Calendar dataset key, e.g. TARGET2-EUR") String datasetKey,
            @ToolParam(description = "Previous immutable version hash") String fromVersion,
            @ToolParam(description = "New immutable version hash") String toVersion
    ) {
        TenantId tenant = tenantSupplier.currentTenant();
        return queryService.explainDiff(
                tenant,
                DatasetKey.of(datasetKey),
                VersionHash.of(fromVersion),
                VersionHash.of(toVersion)
        );
    }

    @Tool(description = "Return a concise human-readable summary grounded in the deterministic holiday diff between two calendar versions.")
    public String summarizeHolidayDiff(
            @ToolParam(description = "Calendar dataset key, e.g. TARGET2-EUR") String datasetKey,
            @ToolParam(description = "Previous immutable version hash") String fromVersion,
            @ToolParam(description = "New immutable version hash") String toVersion
    ) {
        CalendarDiff diff = explainHolidayDiff(datasetKey, fromVersion, toVersion);
        return summarizer.explainDiff(datasetKey, diff);
    }

    @Tool(description = "Triage a malformed DLQ ingestion payload into a structured DriftSummary using deterministic fallback rules.")
    public DriftSummary summarizeSchemaDrift(
            @ToolParam(description = "Raw upstream payload stored in the DLQ") String rawPayload,
            @ToolParam(description = "Error reason captured during ingestion") String errorReason
    ) {
        return summarizer.summarizeDrift(rawPayload, errorReason);
    }
}
