package io.calensync.readapi;

import io.calensync.domain.model.TenantId;
import io.calensync.ingestion.CountrySyncService;
import io.calensync.ingestion.DeltaSyncService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Year;

/**
 * Admin endpoints (protected by {@link AdminAuthFilter}) to trigger live country holiday syncs
 * (single year or configurable rolling multi-year horizon, default 5 years) and inspect delta-ingestion metrics.
 */
@RestController
@RequestMapping("/api/v1/admin/sync")
public class AdminIngestionController {

    public record SyncStats(long appliedCount, long deltaSkipCount, double deltaSkipRatio, long dlqCount, int defaultYearsAhead) {
    }

    private final CountrySyncService countrySyncService;
    private final DeltaSyncService deltaSyncService;
    private final TenantHeaderResolver tenantResolver;

    public AdminIngestionController(
            CountrySyncService countrySyncService,
            DeltaSyncService deltaSyncService,
            TenantHeaderResolver tenantResolver
    ) {
        this.countrySyncService = countrySyncService;
        this.deltaSyncService = deltaSyncService;
        this.tenantResolver = tenantResolver;
    }

    @PostMapping("/countries/{countryCode}")
    public DeltaSyncService.SyncResult syncCountry(
            @PathVariable String countryCode,
            @RequestParam(defaultValue = "2026") int year,
            HttpServletRequest request
    ) {
        TenantId tenant = tenantResolver.resolve(request);
        return countrySyncService.syncCountry(tenant, countryCode, year);
    }

    @PostMapping("/countries/{countryCode}/range")
    public DeltaSyncService.SyncResult syncCountryRange(
            @PathVariable String countryCode,
            @RequestParam(required = false) Integer startYear,
            @RequestParam(required = false) Integer yearsAhead,
            HttpServletRequest request
    ) {
        TenantId tenant = tenantResolver.resolve(request);
        int effectiveStart = startYear != null ? startYear : Year.now().getValue();
        int effectiveYears = yearsAhead != null ? yearsAhead : countrySyncService.defaultYearsAhead();
        return countrySyncService.syncCountryRange(tenant, countryCode, effectiveStart, effectiveYears);
    }

    @PostMapping("/all-countries")
    public CountrySyncService.BatchSyncReport syncAllCountries(
            @RequestParam(defaultValue = "2026") int year,
            HttpServletRequest request
    ) {
        TenantId tenant = tenantResolver.resolve(request);
        return countrySyncService.syncAllCountries(tenant, year);
    }

    @PostMapping("/all-countries/range")
    public CountrySyncService.MultiYearBatchSyncReport syncAllCountriesRange(
            @RequestParam(required = false) Integer startYear,
            @RequestParam(required = false) Integer yearsAhead,
            HttpServletRequest request
    ) {
        TenantId tenant = tenantResolver.resolve(request);
        int effectiveStart = startYear != null ? startYear : Year.now().getValue();
        int effectiveYears = yearsAhead != null ? yearsAhead : countrySyncService.defaultYearsAhead();
        return countrySyncService.syncAllCountriesRange(tenant, effectiveStart, effectiveYears);
    }

    @GetMapping("/stats")
    public SyncStats stats() {
        return new SyncStats(
                deltaSyncService.appliedCount(),
                deltaSyncService.deltaSkipCount(),
                deltaSyncService.deltaSkipRatio(),
                deltaSyncService.dlqCount(),
                countrySyncService.defaultYearsAhead()
        );
    }
}
