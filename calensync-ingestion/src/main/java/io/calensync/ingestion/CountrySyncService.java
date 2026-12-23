package io.calensync.ingestion;

import io.calensync.domain.model.CalendarRevision;
import io.calensync.domain.model.CutOffRule;
import io.calensync.domain.model.DatasetKey;
import io.calensync.domain.model.HolidayEntry;
import io.calensync.domain.model.TenantId;
import io.calensync.domain.model.VersionHash;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Coordinates single-country, all-country, and configurable multi-year rolling delta syncs
 * using {@link ResilientSourceConnector} and {@link DeltaSyncService}.
 */
public class CountrySyncService {

    public static final int DEFAULT_YEARS_AHEAD = 5;
    public static final int MAX_YEARS_AHEAD = 20;
    private static final Set<DayOfWeek> DEFAULT_WEEKEND = Set.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);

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

    public record MultiYearBatchSyncReport(
            int startYear,
            int endYear,
            int yearsAhead,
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
    private final int defaultYearsAhead;

    public CountrySyncService(DeltaSyncService deltaSyncService, String nagerBaseUrl) {
        this(deltaSyncService, nagerBaseUrl, DEFAULT_YEARS_AHEAD);
    }

    public CountrySyncService(DeltaSyncService deltaSyncService, String nagerBaseUrl, int defaultYearsAhead) {
        this.deltaSyncService = Objects.requireNonNull(deltaSyncService, "deltaSyncService must not be null");
        this.nagerBaseUrl = Objects.requireNonNull(nagerBaseUrl, "nagerBaseUrl must not be null");
        this.defaultYearsAhead = validateYearsAhead(defaultYearsAhead);
    }

    public int defaultYearsAhead() {
        return defaultYearsAhead;
    }

    public static int validateYearsAhead(int yearsAhead) {
        if (yearsAhead < 1 || yearsAhead > MAX_YEARS_AHEAD) {
            throw new IllegalArgumentException("yearsAhead must be between 1 and " + MAX_YEARS_AHEAD);
        }
        return yearsAhead;
    }

    public DeltaSyncService.SyncResult syncCountry(TenantId tenantId, String countryCode, int year) {
        NagerDateSourceConnector raw = new NagerDateSourceConnector(nagerBaseUrl, year);
        SourceConnector resilient = new ResilientSourceConnector(raw, 2, 5, Duration.ofSeconds(30));
        DatasetKey key = NagerDateSourceConnector.datasetKeyForCountry(countryCode);
        return deltaSyncService.sync(tenantId, key, resilient);
    }

    public DeltaSyncService.SyncResult syncCountryRange(TenantId tenantId, String countryCode, int startYear, int yearsAhead) {
        int validYears = validateYearsAhead(yearsAhead);
        int endYear = startYear + validYears - 1;
        DatasetKey key = NagerDateSourceConnector.datasetKeyForCountry(countryCode);

        SourceConnector multiYearConnector = new SourceConnector() {
            @Override
            public String sourceName() {
                return "nager-date-" + startYear + "-" + endYear;
            }

            @Override
            public FetchResponse fetch(FetchRequest request) {
                Map<LocalDate, HolidayEntry> mergedEntries = new LinkedHashMap<>();
                StringBuilder combinedPayload = new StringBuilder();
                for (int y = startYear; y <= endYear; y++) {
                    NagerDateSourceConnector raw = new NagerDateSourceConnector(nagerBaseUrl, y);
                    SourceConnector resilient = new ResilientSourceConnector(raw, 2, 5, Duration.ofSeconds(30));
                    FetchResponse resp = resilient.fetch(new FetchRequest(request.tenantId(), request.datasetKey(), null, null));
                    if (resp instanceof Malformed m) {
                        return m;
                    }
                    if (resp instanceof Payload p) {
                        mergedEntries.putAll(p.revision().specialDays());
                        combinedPayload.append(y).append(':').append(p.rawJson()).append('\n');
                    }
                }
                String rawCombined = combinedPayload.toString();
                String shortHash = DeltaSyncService.sha256Hex(rawCombined).substring(0, 8);
                VersionHash versionHash = VersionHash.of(startYear + "-" + endYear + "-" + shortHash);
                String etag = "\"" + key.value().toLowerCase(Locale.ROOT) + "-" + versionHash.value() + "\"";
                CalendarRevision revision = new CalendarRevision(
                        tenantId,
                        key,
                        versionHash,
                        Instant.now(),
                        null,
                        DEFAULT_WEEKEND,
                        CutOffRule.of(ZoneId.of("UTC"), LocalTime.of(17, 0)),
                        mergedEntries,
                        etag
                );
                return new Payload(rawCombined, etag, Instant.now(), revision);
            }
        };

        return deltaSyncService.sync(tenantId, key, multiYearConnector);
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

    public MultiYearBatchSyncReport syncAllCountriesRange(TenantId tenantId, int startYear, int yearsAhead) {
        int validYears = validateYearsAhead(yearsAhead);
        int endYear = startYear + validYears - 1;
        List<NagerDateSourceConnector.CountryInfo> countries =
                new NagerDateSourceConnector(nagerBaseUrl, startYear).listAvailableCountries();

        int applied = 0;
        int skipped = 0;
        int dlq = 0;
        int failed = 0;
        List<String> failedCountries = new ArrayList<>();

        for (NagerDateSourceConnector.CountryInfo info : countries) {
            try {
                DeltaSyncService.SyncResult res = syncCountryRange(tenantId, info.countryCode(), startYear, validYears);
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
        return new MultiYearBatchSyncReport(startYear, endYear, validYears, countries.size(), applied, skipped, dlq, failed, failedCountries);
    }
}
