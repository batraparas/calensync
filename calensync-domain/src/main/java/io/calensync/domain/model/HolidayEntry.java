package io.calensync.domain.model;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Objects;

public record HolidayEntry(
        LocalDate date,
        String name,
        DayType dayType,
        LocalTime earlyCutOff
) {
    public HolidayEntry {
        Objects.requireNonNull(date, "date must not be null");
        Objects.requireNonNull(name, "name must not be null");
        Objects.requireNonNull(dayType, "dayType must not be null");
        if (name.isBlank()) {
            throw new IllegalArgumentException("holiday name must not be blank");
        }
        if (dayType == DayType.HALF_DAY && earlyCutOff == null) {
            throw new IllegalArgumentException("HALF_DAY entry requires an earlyCutOff time");
        }
        if (dayType == DayType.HOLIDAY && earlyCutOff != null) {
            throw new IllegalArgumentException("HOLIDAY entry must not specify an earlyCutOff time");
        }
        name = name.trim();
    }

    public static HolidayEntry holiday(LocalDate date, String name) {
        return new HolidayEntry(date, name, DayType.HOLIDAY, null);
    }

    public static HolidayEntry halfDay(LocalDate date, String name, LocalTime earlyCutOff) {
        return new HolidayEntry(date, name, DayType.HALF_DAY, earlyCutOff);
    }
}
