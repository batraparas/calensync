package io.calensync.domain.model;

import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Objects;

public record CutOffRule(
        ZoneId zoneId,
        LocalTime standardCutOff,
        LocalTime defaultHalfDayCutOff
) {
    public CutOffRule {
        Objects.requireNonNull(zoneId, "zoneId must not be null");
        Objects.requireNonNull(standardCutOff, "standardCutOff must not be null");
    }

    public static CutOffRule of(ZoneId zoneId, LocalTime standardCutOff) {
        return new CutOffRule(zoneId, standardCutOff, null);
    }

    public LocalTime cutOffFor(DayType dayType, HolidayEntry entry) {
        return switch (dayType) {
            case BUSINESS_DAY -> standardCutOff;
            case HALF_DAY -> {
                if (entry != null && entry.earlyCutOff() != null) {
                    yield entry.earlyCutOff();
                }
                yield defaultHalfDayCutOff != null ? defaultHalfDayCutOff : standardCutOff;
            }
            case HOLIDAY, WEEKEND -> null;
        };
    }
}
