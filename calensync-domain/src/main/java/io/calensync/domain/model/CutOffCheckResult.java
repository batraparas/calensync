package io.calensync.domain.model;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Objects;

public record CutOffCheckResult(
        boolean openNow,
        Instant evaluatedAt,
        Instant nextCutOff,
        ZoneId zoneId,
        DayType dayType,
        String reason
) {
    public CutOffCheckResult {
        Objects.requireNonNull(evaluatedAt, "evaluatedAt must not be null");
        Objects.requireNonNull(nextCutOff, "nextCutOff must not be null");
        Objects.requireNonNull(zoneId, "zoneId must not be null");
        Objects.requireNonNull(dayType, "dayType must not be null");
        Objects.requireNonNull(reason, "reason must not be null");
    }
}
