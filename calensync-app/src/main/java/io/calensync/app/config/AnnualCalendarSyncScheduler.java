package io.calensync.app.config;

import io.calensync.domain.model.TenantId;
import io.calensync.ingestion.CountrySyncService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Year;
import java.time.ZoneId;

/**
 * Rolling multi-year auto-sync scheduler.
 * Defaults to running on January 1st at 00:00 UTC every year to pull the next horizon year
 * ({@code currentYear .. currentYear + yearsAhead - 1}, default 5 years).
 * Developers can customize cron, timezone, horizon, tenant, or disable it entirely via config/env vars.
 */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "calensync.ingestion.auto-sync.enabled", havingValue = "true", matchIfMissing = true)
public class AnnualCalendarSyncScheduler {

    private static final Logger log = LoggerFactory.getLogger(AnnualCalendarSyncScheduler.class);

    private final CountrySyncService countrySyncService;
    private final TenantId tenantId;
    private final ZoneId zoneId;

    public AnnualCalendarSyncScheduler(
            CountrySyncService countrySyncService,
            @Value("${calensync.ingestion.auto-sync.tenant:default}") String tenant,
            @Value("${calensync.ingestion.auto-sync.zone:UTC}") String zone
    ) {
        this.countrySyncService = countrySyncService;
        this.tenantId = TenantId.of(tenant);
        this.zoneId = ZoneId.of(zone);
    }

    @Scheduled(
            cron = "${calensync.ingestion.auto-sync.cron:0 0 0 1 1 *}",
            zone = "${calensync.ingestion.auto-sync.zone:UTC}"
    )
    public void syncNextHorizon() {
        int startYear = Year.now(zoneId).getValue();
        int yearsAhead = countrySyncService.defaultYearsAhead();
        log.info("annual_sync_started tenant={} startYear={} yearsAhead={}", tenantId, startYear, yearsAhead);
        CountrySyncService.MultiYearBatchSyncReport report =
                countrySyncService.syncAllCountriesRange(tenantId, startYear, yearsAhead);
        log.info("annual_sync_completed range={}-{} total={} applied={} skipped={} dlq={} failed={}",
                report.startYear(), report.endYear(), report.totalCountries(),
                report.applied(), report.skipped(), report.routedToDlq(), report.failed());
    }
}
