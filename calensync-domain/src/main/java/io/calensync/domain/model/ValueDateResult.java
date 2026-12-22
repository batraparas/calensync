package io.calensync.domain.model;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

public record ValueDateResult(
        LocalDate valueDate,
        LocalDate submissionDate,
        boolean rolledDueToCutOff,
        int nonBusinessDaysSkipped,
        List<String> skipReasons,
        String versionSummary
) {
    public ValueDateResult {
        Objects.requireNonNull(valueDate, "valueDate must not be null");
        Objects.requireNonNull(submissionDate, "submissionDate must not be null");
        Objects.requireNonNull(skipReasons, "skipReasons must not be null");
        Objects.requireNonNull(versionSummary, "versionSummary must not be null");
        skipReasons = List.copyOf(skipReasons);
    }
}
