package io.calensync.ingestion;

import io.calensync.domain.model.DatasetKey;
import io.calensync.domain.model.TenantId;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ResilientSourceConnectorTest {

    private static final SourceConnector.FetchRequest REQ = new SourceConnector.FetchRequest(
            TenantId.of("acme"), DatasetKey.of("TARGET2-EUR"), null, null
    );

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> now;
        private MutableClock(Instant start) { this.now = new AtomicReference<>(start); }
        private void advance(Duration d) { now.updateAndGet(t -> t.plus(d)); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now.get(); }
    }

    @Test
    void retriesTransientFailureAndSucceeds() {
        AtomicInteger calls = new AtomicInteger();
        SourceConnector flaky = new SourceConnector() {
            @Override public String sourceName() { return "flaky-ecb"; }
            @Override public FetchResponse fetch(FetchRequest request) {
                if (calls.incrementAndGet() < 3) {
                    throw new RuntimeException("HTTP 429 Too Many Requests");
                }
                return new NotModified("\"e1\"");
            }
        };

        ResilientSourceConnector resilient = new ResilientSourceConnector(flaky, 3, 2, Duration.ofSeconds(30));
        assertInstanceOf(SourceConnector.NotModified.class, resilient.fetch(REQ));
        assertEquals(3, calls.get());
        assertEquals(ResilientSourceConnector.CircuitState.CLOSED, resilient.circuitState());
    }

    @Test
    void opensCircuitAfterThresholdAndClosesAfterRecovery() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-23T00:00:00Z"));
        AtomicInteger shouldFail = new AtomicInteger(1);
        SourceConnector upstream = new SourceConnector() {
            @Override public String sourceName() { return "unstable-ecb"; }
            @Override public FetchResponse fetch(FetchRequest request) {
                if (shouldFail.get() == 1) {
                    throw new RuntimeException("upstream timeout");
                }
                return new NotModified("\"e2\"");
            }
        };

        ResilientSourceConnector resilient = new ResilientSourceConnector(upstream, 2, 2, Duration.ofSeconds(30), clock);

        assertThrows(RuntimeException.class, () -> resilient.fetch(REQ));
        assertEquals(ResilientSourceConnector.CircuitState.CLOSED, resilient.circuitState());

        assertThrows(RuntimeException.class, () -> resilient.fetch(REQ));
        assertEquals(ResilientSourceConnector.CircuitState.OPEN, resilient.circuitState());

        // Fast-fails while OPEN
        assertThrows(ResilientSourceConnector.CircuitOpenException.class, () -> resilient.fetch(REQ));

        // After openDuration elapses -> HALF_OPEN probe succeeds -> CLOSED
        shouldFail.set(0);
        clock.advance(Duration.ofSeconds(30));
        assertInstanceOf(SourceConnector.NotModified.class, resilient.fetch(REQ));
        assertEquals(ResilientSourceConnector.CircuitState.CLOSED, resilient.circuitState());
    }
}
