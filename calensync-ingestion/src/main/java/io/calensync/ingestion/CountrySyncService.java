package io.calensync.ingestion;

import io.calensync.domain.model.DatasetKey;
import io.calensync.domain.model.TenantId;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Coordinates single-country and all-country delta syncs using {@link ResilientSourceConnector}
 * and {@link DeltaSyncService}.
 */
public class CountrySyncService {

    public record BatchSyncReport(
            int year,
            int totalCountries,
            int applied,
            int skipped,
            int routedToDlq,
            int failed,
            List<String> failedCountries
    ) {
    }

    private final DeltaSyncService deltaSyncService;
    private final String nagerBaseUrl;

    public CountrySyncService(DeltaSyncService deltaSyncService, String nagerBaseUrl) {
        this.deltaSyncService = Objects.requireNonNull(deltaSyncService, "deltaSyncService must not be null");
        this.nagerBaseUrl = Objects.requireNonNull(nagerBaseUrl, "nagerBaseUrl must not be null");
    }

    public DeltaSyncService.SyncResult syncCountry(TenantId tenantId, String countryCode, int year) {
        NagerDateSourceConnector raw = new NagerDateSourceConnector(nagerBaseUrl, year);
        SourceConnector resilient = new ResilientSourceConnector(raw, 2, 5, Duration.ofSeconds(30));
        DatasetKey key = NagerDateSourceConnector.datasetKeyForCountry(countryCode);
        return deltaSyncService.sync(tenantId, key, resilient);
    }

    public BatchSyncReport syncAllCountries(TenantId tenantId, int year) {
        NagerDateSourceConnector raw = new NagerDateSourceConnector(nagerBaseUrl, year);
        SourceConnector resilient = new ResilientSourceConnector(raw, 2, 10, Duration.ofSeconds(30));
        List<NagerDateSourceConnector.CountryInfo> countries = raw.listAvailableCountries();

        int applied = 0;
        int skipped = 0;
        int dlq = 0;
        int failed = 0;
        List<String> failedCountries = new ArrayList<>();

        for (NagerDateSourceConnector.CountryInfo info : countries) {
            try {
                DatasetKey key = NagerDateSourceConnector.datasetKeyForCountry(info.countryCode());
                DeltaSyncService.SyncResult res = deltaSyncService.sync(tenantId, key, resilient);
                switch (res.outcome()) {
                    case APPLIED -> applied++;
                    case SKIPPED_NOT_MODIFIED, SKIPPED_SAME_HASH, SKIPPED_LOCKED -> skipped++;
                    case ROUTED_TO_DLQ -> dlq++;
                }
            } catch (RuntimeException ex) {
                failed++;
                failedCountries.add(info.countryCode() + ": " + ex.getMessage());
            }
        }
        return new BatchSyncReport(year, countries.size(), applied, skipped, dlq, failed, failedCountries);
    }
}
