package io.calensync.domain.model;

import java.util.Locale;
import java.util.Objects;

public record CorridorDefinition(
        String corridorCode,
        DatasetKey sourceCalendar,
        DatasetKey targetCalendar,
        int settlementDays,
        CutOffRule corridorCutOff
) {
    public CorridorDefinition {
        Objects.requireNonNull(corridorCode, "corridorCode must not be null");
        Objects.requireNonNull(sourceCalendar, "sourceCalendar must not be null");
        Objects.requireNonNull(targetCalendar, "targetCalendar must not be null");
        Objects.requireNonNull(corridorCutOff, "corridorCutOff must not be null");
        if (corridorCode.isBlank()) {
            throw new IllegalArgumentException("corridorCode must not be blank");
        }
        if (settlementDays < 0 || settlementDays > 30) {
            throw new IllegalArgumentException("settlementDays must be between 0 and 30");
        }
        corridorCode = corridorCode.trim().toUpperCase(Locale.ROOT);
    }
}
