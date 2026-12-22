package io.calensync.domain.model;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Objects;

public record BusinessDayWindow(
        LocalDate date,
        boolean open,
        DayType dayType,
        LocalTime effectiveCutOff,
        String note
) {
    public BusinessDayWindow {
        Objects.requireNonNull(date, "date must not be null");
        Objects.requireNonNull(dayType, "dayType must not be null");
    }
}
