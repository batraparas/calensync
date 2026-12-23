package io.calensync.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.calensync.domain.model.CalendarRevision;
import io.calensync.domain.model.CutOffRule;
import io.calensync.domain.model.DatasetKey;
import io.calensync.domain.model.HolidayEntry;
import io.calensync.domain.model.TenantId;
import io.calensync.domain.model.VersionHash;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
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
 * Live {@link SourceConnector} backed by the public Nager.Date API (200+ countries, zero API key required).
 * Supports conditional ETag/If-None-Match (304 Not Modified) and routes malformed payloads to DLQ.
 */
public class NagerDateSourceConnector implements SourceConnector {

    public static final String DEFAULT_BASE_URL = "https://date.nager.at";
    private static final Set<DayOfWeek> DEFAULT_WEEKEND = Set.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);
    private static final HttpClient SHARED_HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private static final ObjectMapper SHARED_MAPPER = new ObjectMapper();

    public record CountryInfo(String countryCode, String name) {
    }

    private final String baseUrl;
    private final int year;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public NagerDateSourceConnector(String baseUrl, int year) {
        this(baseUrl, year, SHARED_HTTP_CLIENT, SHARED_MAPPER);
    }

    public NagerDateSourceConnector(String baseUrl, int year, HttpClient httpClient, ObjectMapper objectMapper) {
        this.baseUrl = Objects.requireNonNull(baseUrl, "baseUrl must not be null").replaceAll("/+$", "");
        this.year = year;
        this.httpClient = Objects.requireNonNull(httpClient, "httpClient must not be null");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
    }

    @Override
    public String sourceName() {
        return "nager-date-" + year;
    }

    public List<CountryInfo> listAvailableCountries() {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/v3/AvailableCountries"))
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json")
                .GET()
                .build();
        try {
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                throw new IllegalStateException("Nager.Date AvailableCountries returned HTTP " + resp.statusCode());
            }
            JsonNode array = objectMapper.readTree(resp.body());
            List<CountryInfo> countries = new ArrayList<>();
            for (JsonNode node : array) {
                String code = node.path("countryCode").asText("");
                String name = node.path("name").asText("");
                if (!code.isBlank()) {
                    countries.add(new CountryInfo(code.toUpperCase(Locale.ROOT), name));
                }
            }
            return countries;
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new IllegalStateException("Failed to fetch available countries from Nager.Date", ex);
        }
    }

    @Override
    public FetchResponse fetch(FetchRequest request) {
        String countryCode = extractCountryCode(request.datasetKey());
        String url = baseUrl + "/api/v3/PublicHolidays/" + year + "/" + countryCode;

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json")
                .GET();

        if (request.ifNoneMatchEtag() != null && !request.ifNoneMatchEtag().isBlank()) {
            builder.header("If-None-Match", request.ifNoneMatchEtag());
        }

        try {
            HttpResponse<String> resp = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            int status = resp.statusCode();
            if (status == 304) {
                return new NotModified(resp.headers().firstValue("ETag").orElse(request.ifNoneMatchEtag()));
            }
            if (status == 204) {
                return buildPayload(request.tenantId(), request.datasetKey(), "[]", resp.headers().firstValue("ETag").orElse(null));
            }
            if (status == 404) {
                return new Malformed("HTTP 404 for " + countryCode, "Country code not supported by Nager.Date: " + countryCode);
            }
            if (status >= 500 || status == 429) {
                throw new IllegalStateException("Upstream transient error HTTP " + status + " for " + countryCode);
            }
            if (status != 200) {
                return new Malformed(resp.body(), "Unexpected HTTP " + status + " for " + countryCode);
            }
            return buildPayload(request.tenantId(), request.datasetKey(), resp.body(), resp.headers().firstValue("ETag").orElse(null));
        } catch (IOException ex) {
            throw new IllegalStateException("I/O error fetching " + countryCode + " holidays", ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted fetching " + countryCode + " holidays", ex);
        }
    }

    private FetchResponse buildPayload(TenantId tenantId, DatasetKey datasetKey, String rawJson, String etag) {
        try {
            JsonNode array = objectMapper.readTree(rawJson);
            if (!array.isArray()) {
                return new Malformed(rawJson, "Schema drift: expected JSON array of public holidays");
            }
            Map<LocalDate, HolidayEntry> entries = new LinkedHashMap<>();
            for (JsonNode node : array) {
                String dateStr = node.path("date").asText(null);
                String name = node.path("name").asText(null);
                if (dateStr == null || name == null || name.isBlank()) {
                    return new Malformed(rawJson, "Schema drift: holiday entry missing date or name");
                }
                LocalDate date = LocalDate.parse(dateStr);
                // Keep first official entry if multiple regional names exist for the same date.
                entries.putIfAbsent(date, HolidayEntry.holiday(date, name));
            }

            String shortHash = DeltaSyncService.sha256Hex(rawJson).substring(0, 8);
            VersionHash versionHash = VersionHash.of(year + "-" + shortHash);
            String effectiveEtag = etag != null ? etag : "\"" + datasetKey.value().toLowerCase(Locale.ROOT) + "-" + versionHash.value() + "\"";

            CalendarRevision revision = new CalendarRevision(
                    tenantId,
                    datasetKey,
                    versionHash,
                    Instant.now(),
                    null,
                    DEFAULT_WEEKEND,
                    CutOffRule.of(ZoneId.of("UTC"), LocalTime.of(17, 0)),
                    entries,
                    effectiveEtag
            );
            return new Payload(rawJson, effectiveEtag, Instant.now(), revision);
        } catch (Exception ex) {
            return new Malformed(rawJson, "Malformed holiday JSON: " + ex.getMessage());
        }
    }

    private static String extractCountryCode(DatasetKey datasetKey) {
        String raw = datasetKey.value();
        return raw.startsWith("CC-") ? raw.substring(3) : raw;
    }

    public static DatasetKey datasetKeyForCountry(String countryCode) {
        return DatasetKey.of("CC-" + countryCode.trim().toUpperCase(Locale.ROOT));
    }
}
