package io.calensync.readapi;

import io.calensync.application.CalendarQueryService;
import io.calensync.domain.model.BusinessDayWindow;
import io.calensync.domain.model.CalendarDiff;
import io.calensync.domain.model.CalendarRevision;
import io.calensync.domain.model.CorridorDefinition;
import io.calensync.domain.model.CutOffCheckResult;
import io.calensync.domain.model.CutOffRule;
import io.calensync.domain.model.DatasetKey;
import io.calensync.domain.model.TenantId;
import io.calensync.domain.model.ValueDateResult;
import io.calensync.domain.model.VersionHash;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

@RestController
@RequestMapping("/api/v1")
public class CalendarReadController {

    private final CalendarQueryService queryService;
    private final TenantHeaderResolver tenantResolver;

    public CalendarReadController(CalendarQueryService queryService, TenantHeaderResolver tenantResolver) {
        this.queryService = queryService;
        this.tenantResolver = tenantResolver;
    }

    @GetMapping("/calendars/{datasetKey}/days/{date}")
    public ResponseEntity<BusinessDayWindow> getDay(
            @PathVariable String datasetKey,
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch,
            HttpServletRequest request
    ) {
        TenantId tenant = tenantResolver.resolve(request);
        DatasetKey key = DatasetKey.of(datasetKey);
        CalendarRevision active = queryService.getActiveRevision(tenant, key);
        String etag = active.etag() != null ? active.etag() : "\"" + active.versionHash().value() + "\"";

        if (etag.equals(ifNoneMatch)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).build();
        }

        BusinessDayWindow window = queryService.getDayWindow(tenant, key, date);
        return ResponseEntity.ok().eTag(etag).body(window);
    }

    @GetMapping("/calendars/{datasetKey}/cut-off")
    public CutOffCheckResult checkCutOff(
            @PathVariable String datasetKey,
            @RequestParam(required = false) Instant at,
            HttpServletRequest request
    ) {
        TenantId tenant = tenantResolver.resolve(request);
        Instant effectiveAt = at != null ? at : Instant.now();
        return queryService.checkCutOff(tenant, DatasetKey.of(datasetKey), effectiveAt);
    }

    @GetMapping("/corridors/value-date")
    public ValueDateResult getEarliestValueDate(
            @RequestParam String source,
            @RequestParam String target,
            @RequestParam(defaultValue = "1") int settlementDays,
            @RequestParam(defaultValue = "UTC") String zoneId,
            @RequestParam(defaultValue = "15:00") String cutOffTime,
            @RequestParam(required = false) Instant submittedAt,
            HttpServletRequest request
    ) {
        TenantId tenant = tenantResolver.resolve(request);
        CorridorDefinition corridor = new CorridorDefinition(
                source + "-" + target,
                DatasetKey.of(source),
                DatasetKey.of(target),
                settlementDays,
                CutOffRule.of(ZoneId.of(zoneId), LocalTime.parse(cutOffTime))
        );
        return queryService.earliestValueDate(tenant, corridor, submittedAt != null ? submittedAt : Instant.now());
    }

    @GetMapping("/calendars/{datasetKey}/diff")
    public CalendarDiff explainDiff(
            @PathVariable String datasetKey,
            @RequestParam String fromVersion,
            @RequestParam String toVersion,
            HttpServletRequest request
    ) {
        TenantId tenant = tenantResolver.resolve(request);
        return queryService.explainDiff(
                tenant,
                DatasetKey.of(datasetKey),
                VersionHash.of(fromVersion),
                VersionHash.of(toVersion)
        );
    }
}
