package io.calensync.readapi;

import io.calensync.domain.model.TenantId;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TenantRateLimiterTest {

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> now;

        private MutableClock(Instant start) {
            this.now = new AtomicReference<>(start);
        }

        private void advance(Duration d) {
            now.updateAndGet(t -> t.plus(d));
        }

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now.get(); }
    }

    @Test
    void enforcesPerTenantBurstLimitAndRefillsOverTime() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-23T00:00:00Z"));
        TenantRateLimiter limiter = new TenantRateLimiter(2, Duration.ofSeconds(10), clock);
        TenantId acme = TenantId.of("acme");
        TenantId globex = TenantId.of("globex");

        assertTrue(limiter.tryConsume(acme));
        assertTrue(limiter.tryConsume(acme));
        assertFalse(limiter.tryConsume(acme));

        // Isolated per tenant
        assertTrue(limiter.tryConsume(globex));

        // Refill 1 token after 5s (capacity 2 / 10s)
        clock.advance(Duration.ofSeconds(5));
        assertTrue(limiter.tryConsume(acme));
        assertFalse(limiter.tryConsume(acme));
    }
}
