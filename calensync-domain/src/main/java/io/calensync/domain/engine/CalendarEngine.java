package io.calensync.domain.engine;

import io.calensync.domain.model.BusinessDayWindow;
import io.calensync.domain.model.CalendarDiff;
import io.calensync.domain.model.CalendarRevision;
import io.calensync.domain.model.CorridorDefinition;
import io.calensync.domain.model.CutOffCheckResult;
import io.calensync.domain.model.DayType;
import io.calensync.domain.model.HolidayEntry;
import io.calensync.domain.model.ValueDateResult;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;

/**
 * Pure deterministic calendar, cut-off, and settlement corridor engine.
 * Zero Spring, JPA, HTTP, or LLM dependencies.
 */
public final class CalendarEngine {

    private static final int MAX_ROLL_DAYS = 366;

    public DayType evaluateDay(CalendarRevision revision, LocalDate date) {
        Objects.requireNonNull(revision, "revision must not be null");
        Objects.requireNonNull(date, "date must not be null");

        HolidayEntry special = revision.specialDays().get(date);
        if (special != null) {
            return special.dayType();
        }
        if (revision.weekendDays().contains(date.getDayOfWeek())) {
            return DayType.WEEKEND;
        }
        return DayType.BUSINESS_DAY;
    }

    public boolean isBusinessDay(CalendarRevision revision, LocalDate date) {
        DayType type = evaluateDay(revision, date);
        return type == DayType.BUSINESS_DAY || type == DayType.HALF_DAY;
    }

    public Optional<LocalTime> effectiveCutOff(CalendarRevision revision, LocalDate date) {
        Objects.requireNonNull(revision, "revision must not be null");
        Objects.requireNonNull(date, "date must not be null");

        DayType type = evaluateDay(revision, date);
        HolidayEntry entry = revision.specialDays().get(date);
        return Optional.ofNullable(revision.cutOffRule().cutOffFor(type, entry));
    }

    public CutOffCheckResult checkCutOff(CalendarRevision revision, Instant at) {
        Objects.requireNonNull(revision, "revision must not be null");
        Objects.requireNonNull(at, "at must not be null");

        ZoneId zone = revision.cutOffRule().zoneId();
        ZonedDateTime localNow = at.atZone(zone);
        LocalDate today = localNow.toLocalDate();
        DayType todayType = evaluateDay(revision, today);

        Optional<LocalTime> todayCutOff = effectiveCutOff(revision, today);
        if (todayCutOff.isPresent()) {
            Instant cutOffInstant = today.atTime(todayCutOff.get()).atZone(zone).toInstant();
            if (!at.isAfter(cutOffInstant)) {
                String reason = todayType == DayType.HALF_DAY
                        ? "Open (half-day early cut-off: " + revision.specialDays().get(today).name() + ")"
                        : "Open before standard cut-off";
                return new CutOffCheckResult(true, at, cutOffInstant, zone, todayType, reason);
            }
            Instant nextOpenCutOff = findNextCutOffInstant(revision, today.plusDays(1), zone);
            return new CutOffCheckResult(false, at, nextOpenCutOff, zone, todayType, "Past daily cut-off");
        }

        Instant nextOpenCutOff = findNextCutOffInstant(revision, today.plusDays(1), zone);
        String reason = todayType == DayType.HOLIDAY
                ? "Closed (holiday: " + revision.specialDays().get(today).name() + ")"
                : "Closed (weekend: " + today.getDayOfWeek() + ")";
        return new CutOffCheckResult(false, at, nextOpenCutOff, zone, todayType, reason);
    }

    public ValueDateResult earliestValueDate(
            CalendarRevision source,
            CalendarRevision target,
            CorridorDefinition corridor,
            Instant submittedAt
    ) {
        Objects.requireNonNull(source, "source must not be null");
        Objects.requireNonNull(target, "target must not be null");
        Objects.requireNonNull(corridor, "corridor must not be null");
        Objects.requireNonNull(submittedAt, "submittedAt must not be null");

        ZoneId corridorZone = corridor.corridorCutOff().zoneId();
        ZonedDateTime localSubmitted = submittedAt.atZone(corridorZone);
        LocalDate submissionDate = localSubmitted.toLocalDate();

        LocalDate candidate = submissionDate;
        boolean rolledDueToCutOff = false;
        int nonBusinessDaysSkipped = 0;
        List<String> skipReasons = new ArrayList<>();

        // Step 1: Ensure submission date is valid for both calendars and before cut-off.
        if (!isCorridorOpen(source, target, candidate)) {
            skipReasons.add(describeClosure(source, target, candidate));
            candidate = advanceToNextOpenDay(source, target, candidate.plusDays(1), skipReasons);
            nonBusinessDaysSkipped = skipReasons.size();
        } else {
            Instant cutOffInstant = corridorCutOffInstantForDay(source, target, corridor, candidate);
            if (submittedAt.isAfter(cutOffInstant)) {
                rolledDueToCutOff = true;
                skipReasons.add(candidate + ": rolled past corridor cut-off " + cutOffInstant.atZone(corridorZone).toLocalTime() + " " + corridorZone);
                candidate = advanceToNextOpenDay(source, target, candidate.plusDays(1), skipReasons);
                nonBusinessDaysSkipped = skipReasons.size() - 1;
            }
        }

        // Step 2: Apply T+N settlement days where each day must be open in both calendars.
        int remaining = corridor.settlementDays();
        int guard = 0;
        while (remaining > 0) {
            if (++guard > MAX_ROLL_DAYS * 30) {
                throw new IllegalStateException("No sufficient mutual business days found from " + candidate);
            }
            candidate = candidate.plusDays(1);
            if (isCorridorOpen(source, target, candidate)) {
                remaining--;
            } else {
                nonBusinessDaysSkipped++;
                skipReasons.add(describeClosure(source, target, candidate));
            }
        }

        String versionSummary = source.datasetKey() + "@" + source.versionHash()
                + "+" + target.datasetKey() + "@" + target.versionHash();

        return new ValueDateResult(
                candidate,
                submissionDate,
                rolledDueToCutOff,
                Math.max(0, nonBusinessDaysSkipped),
                skipReasons,
                versionSummary
        );
    }

    public BusinessDayWindow materializeDay(CalendarRevision revision, LocalDate date) {
        Objects.requireNonNull(revision, "revision must not be null");
        Objects.requireNonNull(date, "date must not be null");

        DayType type = evaluateDay(revision, date);
        HolidayEntry special = revision.specialDays().get(date);
        boolean open = type == DayType.BUSINESS_DAY || type == DayType.HALF_DAY;
        LocalTime cutOff = revision.cutOffRule().cutOffFor(type, special);
        String note = special != null ? special.name() : (type == DayType.WEEKEND ? date.getDayOfWeek().name() : null);
        return new BusinessDayWindow(date, open, type, cutOff, note);
    }

    public List<BusinessDayWindow> materializeWindow(
            CalendarRevision revision,
            LocalDate startInclusive,
            LocalDate endInclusive
    ) {
        Objects.requireNonNull(revision, "revision must not be null");
        Objects.requireNonNull(startInclusive, "startInclusive must not be null");
        Objects.requireNonNull(endInclusive, "endInclusive must not be null");
        if (endInclusive.isBefore(startInclusive)) {
            throw new IllegalArgumentException("endInclusive must not be before startInclusive");
        }

        List<BusinessDayWindow> windows = new ArrayList<>();
        for (LocalDate d = startInclusive; !d.isAfter(endInclusive); d = d.plusDays(1)) {
            windows.add(materializeDay(revision, d));
        }
        return windows;
    }

    public CalendarDiff diff(CalendarRevision previous, CalendarRevision current) {
        Objects.requireNonNull(previous, "previous must not be null");
        Objects.requireNonNull(current, "current must not be null");

        Map<LocalDate, HolidayEntry> prevMap = previous.specialDays();
        Map<LocalDate, HolidayEntry> currMap = current.specialDays();

        TreeSet<LocalDate> allDates = new TreeSet<>(prevMap.keySet());
        allDates.addAll(currMap.keySet());

        List<HolidayEntry> added = new ArrayList<>();
        List<HolidayEntry> removed = new ArrayList<>();
        List<HolidayEntry> modified = new ArrayList<>();

        for (LocalDate date : allDates) {
            HolidayEntry prev = prevMap.get(date);
            HolidayEntry curr = currMap.get(date);
            if (prev == null && curr != null) {
                added.add(curr);
            } else if (prev != null && curr == null) {
                removed.add(prev);
            } else if (!Objects.equals(prev, curr)) {
                modified.add(curr);
            }
        }

        added.sort(Comparator.comparing(HolidayEntry::date));
        removed.sort(Comparator.comparing(HolidayEntry::date));
        modified.sort(Comparator.comparing(HolidayEntry::date));

        return new CalendarDiff(previous.versionHash(), current.versionHash(), added, removed, modified);
    }

    private boolean isCorridorOpen(CalendarRevision source, CalendarRevision target, LocalDate date) {
        return isBusinessDay(source, date) && isBusinessDay(target, date);
    }

    private Instant corridorCutOffInstantForDay(
            CalendarRevision source,
            CalendarRevision target,
            CorridorDefinition corridor,
            LocalDate date
    ) {
        DayType sourceType = evaluateDay(source, date);
        DayType targetType = evaluateDay(target, date);

        Instant earliest = date.atTime(corridor.corridorCutOff().standardCutOff())
                .atZone(corridor.corridorCutOff().zoneId())
                .toInstant();

        if (sourceType == DayType.HALF_DAY) {
            LocalTime sCut = source.cutOffRule().cutOffFor(sourceType, source.specialDays().get(date));
            if (sCut != null) {
                Instant sInstant = date.atTime(sCut).atZone(source.cutOffRule().zoneId()).toInstant();
                if (sInstant.isBefore(earliest)) {
                    earliest = sInstant;
                }
            }
        }
        if (targetType == DayType.HALF_DAY) {
            LocalTime tCut = target.cutOffRule().cutOffFor(targetType, target.specialDays().get(date));
            if (tCut != null) {
                Instant tInstant = date.atTime(tCut).atZone(target.cutOffRule().zoneId()).toInstant();
                if (tInstant.isBefore(earliest)) {
                    earliest = tInstant;
                }
            }
        }
        return earliest;
    }

    private LocalDate advanceToNextOpenDay(
            CalendarRevision source,
            CalendarRevision target,
            LocalDate start,
            List<String> skipReasons
    ) {
        LocalDate d = start;
        for (int i = 0; i < MAX_ROLL_DAYS; i++) {
            if (isCorridorOpen(source, target, d)) {
                return d;
            }
            skipReasons.add(describeClosure(source, target, d));
            d = d.plusDays(1);
        }
        throw new IllegalStateException("No mutual business day found within " + MAX_ROLL_DAYS + " days from " + start);
    }

    private Instant findNextCutOffInstant(CalendarRevision revision, LocalDate start, ZoneId zone) {
        LocalDate d = start;
        for (int i = 0; i < MAX_ROLL_DAYS; i++) {
            Optional<LocalTime> cutOff = effectiveCutOff(revision, d);
            if (cutOff.isPresent()) {
                return d.atTime(cutOff.get()).atZone(zone).toInstant();
            }
            d = d.plusDays(1);
        }
        throw new IllegalStateException("No open business day found within " + MAX_ROLL_DAYS + " days from " + start);
    }

    private String describeClosure(CalendarRevision source, CalendarRevision target, LocalDate date) {
        boolean sOpen = isBusinessDay(source, date);
        boolean tOpen = isBusinessDay(target, date);
        if (!sOpen && !tOpen) {
            return date + ": closed in " + source.datasetKey() + " & " + target.datasetKey();
        }
        if (!sOpen) {
            HolidayEntry h = source.specialDays().get(date);
            return date + ": closed in " + source.datasetKey() + " (" + (h != null ? h.name() : date.getDayOfWeek()) + ")";
        }
        HolidayEntry h = target.specialDays().get(date);
        return date + ": closed in " + target.datasetKey() + " (" + (h != null ? h.name() : date.getDayOfWeek()) + ")";
    }
}
