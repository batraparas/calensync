package io.calensync.mcp;

import io.calensync.domain.model.CalendarDiff;
import io.calensync.domain.model.HolidayEntry;
import io.calensync.domain.model.VersionHash;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.annotation.Tool;

import java.lang.reflect.Method;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CalenSyncMcpToolsTest {

    private final DeterministicDriftAndDiffSummarizer summarizer = new DeterministicDriftAndDiffSummarizer();

    @Test
    void exposesAllFiveToolsWithSpringAiAnnotation() {
        List<String> toolMethods = Arrays.stream(CalenSyncMcpTools.class.getDeclaredMethods())
                .filter(m -> m.isAnnotationPresent(Tool.class))
                .map(Method::getName)
                .sorted()
                .toList();

        assertEquals(List.of(
                "checkCorridorCutOff",
                "explainHolidayDiff",
                "getEarliestValueDate",
                "summarizeHolidayDiff",
                "summarizeSchemaDrift"
        ), toolMethods);
    }

    @Test
    void summarizesSchemaDriftDeterministicallyWithoutLlmKey() {
        DriftSummary drift = summarizer.summarizeDrift("{\"oops\":true}", "Schema drift: expected JSON array of public holidays");
        assertEquals("Upstream schema drift detected", drift.headline());
        assertFalse(drift.generatedByAi());

        DriftSummary notFound = summarizer.summarizeDrift("HTTP 404", "Country code not supported: ZZ");
        assertEquals("Unsupported country or dataset code", notFound.headline());
    }

    @Test
    void formatsGroundedHolidayDiffSummary() {
        CalendarDiff diff = new CalendarDiff(
                VersionHash.of("2026-v1"),
                VersionHash.of("2026-v2"),
                List.of(HolidayEntry.holiday(LocalDate.of(2026, 12, 31), "New Year's Eve")),
                List.of(),
                List.of(HolidayEntry.halfDay(LocalDate.of(2026, 12, 24), "Christmas Eve", LocalTime.of(12, 0)))
        );

        String summary = summarizer.explainDiff("TARGET2-EUR", diff);
        assertTrue(summary.contains("TARGET2-EUR (2026-v1 -> 2026-v2)"));
        assertTrue(summary.contains("added 1 [2026-12-31 New Year's Eve]"));
        assertTrue(summary.contains("modified 1 [2026-12-24 Christmas Eve (cut-off 12:00)]"));
    }
}
