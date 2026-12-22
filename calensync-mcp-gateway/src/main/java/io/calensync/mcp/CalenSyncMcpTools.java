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

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Objects;

/**
 * Zero-LLM deterministic MCP tool facade exposing safe, read-only calendar lookups.
 * Tenant ID is strictly resolved via {@link PrincipalTenantSupplier}, never passed as a tool parameter.
 */
public class CalenSyncMcpTools {

    private final CalendarQueryService queryService;
    private final PrincipalTenantSupplier tenantSupplier;

    public CalenSyncMcpTools(CalendarQueryService queryService, PrincipalTenantSupplier tenantSupplier) {
        this.queryService = Objects.requireNonNull(queryService, "queryService must not be null");
        this.tenantSupplier = Objects.requireNonNull(tenantSupplier, "tenantSupplier must not be null");
    }

    public ValueDateResult getEarliestValueDate(
            String sourceCalendar,
            String targetCalendar,
            int settlementDays,
            String zoneId,
            String cutOffTime,
            String submittedAtIso
    ) {
        TenantId tenant = tenantSupplier.currentTenant();
        CorridorDefinition corridor = new CorridorDefinition(
                sourceCalendar + "-" + targetCalendar,
                DatasetKey.of(sourceCalendar),
                DatasetKey.of(targetCalendar),
                settlementDays,
                CutOffRule.of(ZoneId.of(zoneId), LocalTime.parse(cutOffTime))
        );
        Instant submittedAt = submittedAtIso != null ? Instant.parse(submittedAtIso) : Instant.now();
        return queryService.earliestValueDate(tenant, corridor, submittedAt);
    }

    public CutOffCheckResult checkCorridorCutOff(String datasetKey, String atIso) {
        TenantId tenant = tenantSupplier.currentTenant();
        Instant at = atIso != null ? Instant.parse(atIso) : Instant.now();
        return queryService.checkCutOff(tenant, DatasetKey.of(datasetKey), at);
    }

    public CalendarDiff explainHolidayDiff(String datasetKey, String fromVersion, String toVersion) {
        TenantId tenant = tenantSupplier.currentTenant();
        return queryService.explainDiff(
                tenant,
                DatasetKey.of(datasetKey),
                VersionHash.of(fromVersion),
                VersionHash.of(toVersion)
        );
    }
}
