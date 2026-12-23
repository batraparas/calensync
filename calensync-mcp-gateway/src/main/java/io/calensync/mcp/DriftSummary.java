package io.calensync.mcp;

/**
 * Structured output summarizing an upstream schema-drift or malformed DLQ payload.
 * Produced either by a bounded Spring AI ChatClient (when configured) or deterministically as fallback.
 */
public record DriftSummary(
        String headline,
        String likelyCause,
        String recommendedAction,
        boolean generatedByAi
) {
}
