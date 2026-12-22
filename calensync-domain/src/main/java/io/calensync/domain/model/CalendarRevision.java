package io.calensync.domain.model;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public record CalendarRevision(
        TenantId tenantId,
        DatasetKey datasetKey,
        VersionHash versionHash,
        Instant effectiveFrom,
        Instant effectiveTo,
        Set<DayOfWeek> weekendDays,
        CutOffRule cutOffRule,
        Map<LocalDate, HolidayEntry> specialDays,
        String etag
) {
    public CalendarRevision {
        Objects.requireNonNull(tenantId, "tenantId must not be null");
        Objects.requireNonNull(datasetKey, "datasetKey must not be null");
        Objects.requireNonNull(versionHash, "versionHash must not be null");
        Objects.requireNonNull(effectiveFrom, "effectiveFrom must not be null");
        Objects.requireNonNull(weekendDays, "weekendDays must not be null");
        Objects.requireNonNull(cutOffRule, "cutOffRule must not be null");
        Objects.requireNonNull(specialDays, "specialDays must not be null");
        if (effectiveTo != null && effectiveTo.isBefore(effectiveFrom)) {
            throw new IllegalArgumentException("effectiveTo must not be before effectiveFrom");
        }
        weekendDays = Set.copyOf(weekendDays);
        specialDays = Map.copyOf(specialDays);
    }

    public boolean isEffectiveAt(Instant instant) {
        Objects.requireNonNull(instant, "instant must not be null");
        boolean afterOrAtStart = !instant.isBefore(effectiveFrom);
        boolean beforeEnd = effectiveTo == null || instant.isBefore(effectiveTo);
        return afterOrAtStart && beforeEnd;
    }
}
