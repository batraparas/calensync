package io.calensync.domain.engine;

import io.calensync.domain.model.BusinessDayWindow;
import io.calensync.domain.model.CalendarDiff;
import io.calensync.domain.model.CalendarRevision;
import io.calensync.domain.model.CorridorDefinition;
import io.calensync.domain.model.CutOffCheckResult;
import io.calensync.domain.model.CutOffRule;
import io.calensync.domain.model.DatasetKey;
import io.calensync.domain.model.DayType;
import io.calensync.domain.model.HolidayEntry;
import io.calensync.domain.model.TenantId;
import io.calensync.domain.model.ValueDateResult;
import io.calensync.domain.model.VersionHash;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CalendarEngineTest {

    private final CalendarEngine engine = new CalendarEngine();

    private static final TenantId TENANT = TenantId.of("acme-bank");
    private static final ZoneId CET = ZoneId.of("Europe/Berlin");
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final Set<DayOfWeek> SAT_SUN = Set.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);

    private CalendarRevision target2Revision(String version, Map<LocalDate, HolidayEntry> specialDays) {
        return new CalendarRevision(
                TENANT,
                DatasetKey.of("TARGET2-EUR"),
                VersionHash.of(version),
                Instant.parse("2026-01-01T00:00:00Z"),
                null,
                SAT_SUN,
                new CutOffRule(CET, LocalTime.of(17, 0), LocalTime.of(13, 0)),
                specialDays,
                "\"etag-" + version + "\""
        );
    }

    private CalendarRevision rbiInrRevision(String version, Map<LocalDate, HolidayEntry> specialDays) {
        return new CalendarRevision(
                TENANT,
                DatasetKey.of("RBI-INR"),
                VersionHash.of(version),
                Instant.parse("2026-01-01T00:00:00Z"),
                null,
                SAT_SUN,
                CutOffRule.of(IST, LocalTime.of(16, 30)),
                specialDays,
                "\"etag-inr-" + version + "\""
        );
    }

    @Test
    void evaluateDayDistinguishesBusinessWeekendHolidayAndHalfDay() {
        LocalDate christmas = LocalDate.of(2026, 12, 25);
        LocalDate christmasEve = LocalDate.of(2026, 12, 24);
        CalendarRevision rev = target2Revision("v1", Map.of(
                christmas, HolidayEntry.holiday(christmas, "Christmas Day"),
                christmasEve, HolidayEntry.halfDay(christmasEve, "Christmas Eve", LocalTime.of(12, 0))
        ));

        assertEquals(DayType.BUSINESS_DAY, engine.evaluateDay(rev, LocalDate.of(2026, 12, 23)));
        assertEquals(DayType.HALF_DAY, engine.evaluateDay(rev, christmasEve));
        assertEquals(DayType.HOLIDAY, engine.evaluateDay(rev, christmas));
        assertEquals(DayType.WEEKEND, engine.evaluateDay(rev, LocalDate.of(2026, 12, 26)));

        assertTrue(engine.isBusinessDay(rev, christmasEve));
        assertFalse(engine.isBusinessDay(rev, christmas));
        assertEquals(LocalTime.of(12, 0), engine.effectiveCutOff(rev, christmasEve).orElseThrow());
        assertTrue(engine.effectiveCutOff(rev, christmas).isEmpty());
    }

    @Test
    void checkCutOffReportsOpenBeforeCutOffAndClosedAfter() {
        LocalDate wednesday = LocalDate.of(2026, 12, 23);
        CalendarRevision rev = target2Revision("v1", Map.of());

        CutOffCheckResult before = engine.checkCutOff(rev, wednesday.atTime(16, 59).atZone(CET).toInstant());
        assertTrue(before.openNow());
        assertEquals(DayType.BUSINESS_DAY, before.dayType());

        CutOffCheckResult after = engine.checkCutOff(rev, wednesday.atTime(17, 1).atZone(CET).toInstant());
        assertFalse(after.openNow());
        assertEquals(LocalDate.of(2026, 12, 24), after.nextCutOff().atZone(CET).toLocalDate());
    }

    @Test
    void earliestValueDateRollsOverCutOffWeekendAndCrossBorderHoliday() {
        // Friday Dec 25 is a TARGET2 holiday; Monday Dec 28 is open in both EUR & INR.
        LocalDate dec24 = LocalDate.of(2026, 12, 24);
        LocalDate dec25 = LocalDate.of(2026, 12, 25);
        CalendarRevision eur = target2Revision("v1", Map.of(
                dec24, HolidayEntry.halfDay(dec24, "Christmas Eve", LocalTime.of(12, 0)),
                dec25, HolidayEntry.holiday(dec25, "Christmas Day")
        ));
        CalendarRevision inr = rbiInrRevision("v1", Map.of());
        CorridorDefinition corridor = new CorridorDefinition(
                "EUR-INR",
                eur.datasetKey(),
                inr.datasetKey(),
                1,
                CutOffRule.of(CET, LocalTime.of(15, 0))
        );

        // Submitted at 13:00 CET on Dec 24 (after EUR half-day early cut-off 12:00)
        Instant submitted = dec24.atTime(13, 0).atZone(CET).toInstant();
        ValueDateResult result = engine.earliestValueDate(eur, inr, corridor, submitted);

        assertTrue(result.rolledDueToCutOff());
        assertEquals(LocalDate.of(2026, 12, 29), result.valueDate());
        assertEquals(3, result.nonBusinessDaysSkipped()); // Dec 25 (holiday), Dec 26 (Sat), Dec 27 (Sun)
        assertEquals("TARGET2-EUR@v1+RBI-INR@v1", result.versionSummary());
    }

    @Test
    void earliestValueDateHandlesT0BeforeCutOff() {
        CalendarRevision eur = target2Revision("v1", Map.of());
        CalendarRevision inr = rbiInrRevision("v1", Map.of());
        CorridorDefinition corridor = new CorridorDefinition(
                "EUR-INR-INSTANT",
                eur.datasetKey(),
                inr.datasetKey(),
                0,
                CutOffRule.of(CET, LocalTime.of(15, 0))
        );

        LocalDate wednesday = LocalDate.of(2026, 12, 23);
        ValueDateResult result = engine.earliestValueDate(
                eur, inr, corridor, wednesday.atTime(10, 0).atZone(CET).toInstant()
        );

        assertFalse(result.rolledDueToCutOff());
        assertEquals(wednesday, result.valueDate());
        assertEquals(0, result.nonBusinessDaysSkipped());
    }

    @Test
    void earliestValueDateFromWeekendAdvancesToNextMutualBusinessDay() {
        CalendarRevision eur = target2Revision("v1", Map.of());
        CalendarRevision inr = rbiInrRevision("v1", Map.of());
        CorridorDefinition corridor = new CorridorDefinition(
                "EUR-INR",
                eur.datasetKey(),
                inr.datasetKey(),
                0,
                CutOffRule.of(CET, LocalTime.of(15, 0))
        );

        LocalDate saturday = LocalDate.of(2026, 12, 26);
        ValueDateResult result = engine.earliestValueDate(
                eur, inr, corridor, saturday.atTime(10, 0).atZone(CET).toInstant()
        );

        assertFalse(result.rolledDueToCutOff());
        assertEquals(LocalDate.of(2026, 12, 28), result.valueDate());
        assertEquals(2, result.nonBusinessDaysSkipped());
    }

    @Test
    void materializeWindowPrecomputesLookupFlags() {
        LocalDate dec25 = LocalDate.of(2026, 12, 25);
        CalendarRevision rev = target2Revision("v1", Map.of(
                dec25, HolidayEntry.holiday(dec25, "Christmas Day")
        ));

        List<BusinessDayWindow> windows = engine.materializeWindow(
                rev, LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 26)
        );
        assertEquals(3, windows.size());
        assertTrue(windows.get(0).open());
        assertFalse(windows.get(1).open());
        assertEquals("Christmas Day", windows.get(1).note());
        assertFalse(windows.get(2).open());
        assertEquals(DayType.WEEKEND, windows.get(2).dayType());
    }

    @Test
    void diffDetectsAddedRemovedAndModifiedEntries() {
        LocalDate d1 = LocalDate.of(2026, 1, 1);
        LocalDate d2 = LocalDate.of(2026, 5, 1);
        LocalDate d3 = LocalDate.of(2026, 12, 24);
        LocalDate d4 = LocalDate.of(2026, 12, 25);

        CalendarRevision prev = target2Revision("v1", Map.of(
                d1, HolidayEntry.holiday(d1, "New Year"),
                d2, HolidayEntry.holiday(d2, "Old Labour Day"),
                d3, HolidayEntry.halfDay(d3, "Christmas Eve", LocalTime.of(13, 0))
        ));
        CalendarRevision curr = target2Revision("v2", Map.of(
                d1, HolidayEntry.holiday(d1, "New Year"),
                d3, HolidayEntry.halfDay(d3, "Christmas Eve", LocalTime.of(12, 0)),
                d4, HolidayEntry.holiday(d4, "Christmas Day")
        ));

        CalendarDiff diff = engine.diff(prev, curr);
        assertFalse(diff.isEmpty());
        assertEquals(List.of(HolidayEntry.holiday(d4, "Christmas Day")), diff.added());
        assertEquals(List.of(HolidayEntry.holiday(d2, "Old Labour Day")), diff.removed());
        assertEquals(List.of(HolidayEntry.halfDay(d3, "Christmas Eve", LocalTime.of(12, 0))), diff.modified());
    }

    @Test
    void materializeWindowRejectsReversedRange() {
        CalendarRevision rev = target2Revision("v1", Map.of());
        assertThrows(IllegalArgumentException.class, () ->
                engine.materializeWindow(rev, LocalDate.of(2026, 12, 26), LocalDate.of(2026, 12, 24))
        );
    }

    @Test
    void earliestValueDateComparesCrossTimezoneHalfDayCutOffsByInstant() {
        // Dec 24 is a HALF_DAY in India closing at 14:00 IST (= 08:30 UTC).
        // Corridor cut-off is 15:00 CET (= 14:00 UTC).
        // Submitting at 10:00 UTC (= 11:00 CET, 15:30 IST) MUST roll because India is already closed.
        LocalDate dec24 = LocalDate.of(2026, 12, 24);
        CalendarRevision eur = target2Revision("v1", Map.of());
        CalendarRevision inr = rbiInrRevision("v1", Map.of(
                dec24, HolidayEntry.halfDay(dec24, "India Half Day", LocalTime.of(14, 0))
        ));
        CorridorDefinition corridor = new CorridorDefinition(
                "EUR-INR", eur.datasetKey(), inr.datasetKey(), 0, CutOffRule.of(CET, LocalTime.of(15, 0))
        );

        ValueDateResult result = engine.earliestValueDate(eur, inr, corridor, Instant.parse("2026-12-24T10:00:00Z"));
        assertTrue(result.rolledDueToCutOff());
        assertEquals(LocalDate.of(2026, 12, 25), result.valueDate());
    }
}
