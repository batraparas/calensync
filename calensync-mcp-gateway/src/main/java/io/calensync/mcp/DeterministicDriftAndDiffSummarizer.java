package io.calensync.mcp;

import io.calensync.domain.model.CalendarDiff;
import io.calensync.domain.model.HolidayEntry;

import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Deterministic, zero-cost fallback summarizer for upstream schema drift and calendar diffs.
 * Guarantees CalenSync works safely with zero LLM API keys or during model outages.
 */
public class DeterministicDriftAndDiffSummarizer {

    public DriftSummary summarizeDrift(String rawPayload, String errorReason) {
        String reason = errorReason == null ? "Unknown ingestion error" : errorReason.trim();
        String lower = reason.toLowerCase(Locale.ROOT);

        if (lower.contains("missing") || lower.contains("expected json array")) {
            return new DriftSummary(
                    "Upstream schema drift detected",
                    reason,
                    "Inspect the DLQ payload and update SourceConnector JSON mapping before replaying.",
                    false
            );
        }
        if (lower.contains("404") || lower.contains("not supported")) {
            return new DriftSummary(
                    "Unsupported country or dataset code",
                    reason,
                    "Verify the dataset key matches an upstream ISO country code or disable sync for this code.",
                    false
            );
        }
        if (lower.contains("malformed") || lower.contains("parse")) {
            return new DriftSummary(
                    "Malformed upstream JSON payload",
                    reason,
                    "Check upstream response Content-Type/encoding and confirm no HTML error page was returned.",
                    false
            );
        }
        int len = rawPayload == null ? 0 : rawPayload.length();
        return new DriftSummary(
                "Ingestion payload routed to DLQ (" + len + " bytes)",
                reason,
                "Review the DLQ entry and retry sync once upstream stabilizes.",
                false
        );
    }

    public String explainDiff(String datasetKey, CalendarDiff diff) {
        if (diff.isEmpty()) {
            return datasetKey + ": no holiday changes between " + diff.fromVersion() + " and " + diff.toVersion() + ".";
        }
        StringBuilder sb = new StringBuilder();
        sb.append(datasetKey).append(" (").append(diff.fromVersion()).append(" -> ").append(diff.toVersion()).append("): ");
        if (!diff.added().isEmpty()) {
            sb.append("added ").append(diff.added().size()).append(" [").append(formatEntries(diff.added())).append("]; ");
        }
        if (!diff.removed().isEmpty()) {
            sb.append("removed ").append(diff.removed().size()).append(" [").append(formatEntries(diff.removed())).append("]; ");
        }
        if (!diff.modified().isEmpty()) {
            sb.append("modified ").append(diff.modified().size()).append(" [").append(formatEntries(diff.modified())).append("]; ");
        }
        return sb.toString().trim();
    }

    private String formatEntries(java.util.List<HolidayEntry> entries) {
        return entries.stream()
                .map(e -> e.date() + " " + e.name() + (e.earlyCutOff() != null ? " (cut-off " + e.earlyCutOff() + ")" : ""))
                .collect(Collectors.joining(", "));
    }
}
