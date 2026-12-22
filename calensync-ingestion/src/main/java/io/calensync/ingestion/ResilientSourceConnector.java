package io.calensync.ingestion;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Resilience decorator for {@link SourceConnector} providing:
 * - Bounded retry attempts for transient upstream failures
 * - Circuit breaker (CLOSED -> OPEN -> HALF_OPEN -> CLOSED) to fail fast during outages
 */
public class ResilientSourceConnector implements SourceConnector {

    public enum CircuitState {
        CLOSED,
        OPEN,
        HALF_OPEN
    }

    public static final class CircuitOpenException extends RuntimeException {
        public CircuitOpenException(String sourceName) {
            super("Circuit breaker is OPEN for source=" + sourceName);
        }
    }

    private final SourceConnector delegate;
    private final int maxAttempts;
    private final int failureThreshold;
    private final Duration openDuration;
    private final Clock clock;

    private final AtomicReference<CircuitState> state = new AtomicReference<>(CircuitState.CLOSED);
    private final AtomicInteger consecutiveFailures = new AtomicInteger();
    private final AtomicReference<Instant> openedAt = new AtomicReference<>();

    public ResilientSourceConnector(
            SourceConnector delegate,
            int maxAttempts,
            int failureThreshold,
            Duration openDuration
    ) {
        this(delegate, maxAttempts, failureThreshold, openDuration, Clock.systemUTC());
    }

    public ResilientSourceConnector(
            SourceConnector delegate,
            int maxAttempts,
            int failureThreshold,
            Duration openDuration,
            Clock clock
    ) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be >= 1");
        }
        if (failureThreshold < 1) {
            throw new IllegalArgumentException("failureThreshold must be >= 1");
        }
        this.openDuration = Objects.requireNonNull(openDuration, "openDuration must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.maxAttempts = maxAttempts;
        this.failureThreshold = failureThreshold;
    }

    @Override
    public String sourceName() {
        return delegate.sourceName();
    }

    public CircuitState circuitState() {
        return state.get();
    }

    @Override
    public FetchResponse fetch(FetchRequest request) {
        ensureCircuitAllowsCall();

        RuntimeException lastFailure = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                FetchResponse response = delegate.fetch(request);
                onSuccess();
                return response;
            } catch (RuntimeException ex) {
                lastFailure = ex;
            }
        }

        onFailure();
        throw lastFailure;
    }

    private void ensureCircuitAllowsCall() {
        CircuitState current = state.get();
        if (current == CircuitState.OPEN) {
            Instant opened = openedAt.get();
            if (opened != null && !clock.instant().isBefore(opened.plus(openDuration))) {
                state.compareAndSet(CircuitState.OPEN, CircuitState.HALF_OPEN);
                return;
            }
            throw new CircuitOpenException(delegate.sourceName());
        }
    }

    private void onSuccess() {
        consecutiveFailures.set(0);
        state.set(CircuitState.CLOSED);
        openedAt.set(null);
    }

    private void onFailure() {
        int failures = consecutiveFailures.incrementAndGet();
        if (failures >= failureThreshold || state.get() == CircuitState.HALF_OPEN) {
            state.set(CircuitState.OPEN);
            openedAt.set(clock.instant());
        }
    }
}
