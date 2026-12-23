package io.calensync.readapi;

import io.calensync.domain.model.TenantId;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe per-tenant token-bucket rate limiter.
 * Swappable for Bucket4j + Redis in multi-replica deployments.
 */
public class TenantRateLimiter {

    private static final int MAX_TRACKED_TENANTS = 10_000;

    private final long capacity;
    private final Duration refillPeriod;
    private final Clock clock;
    private final ConcurrentHashMap<TenantId, Bucket> buckets = new ConcurrentHashMap<>();

    public TenantRateLimiter(long capacity, Duration refillPeriod) {
        this(capacity, refillPeriod, Clock.systemUTC());
    }

    public TenantRateLimiter(long capacity, Duration refillPeriod, Clock clock) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be > 0");
        }
        Objects.requireNonNull(refillPeriod, "refillPeriod must not be null");
        if (refillPeriod.isZero() || refillPeriod.isNegative()) {
            throw new IllegalArgumentException("refillPeriod must be positive");
        }
        this.capacity = capacity;
        this.refillPeriod = refillPeriod;
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public boolean tryConsume(TenantId tenantId) {
        Objects.requireNonNull(tenantId, "tenantId must not be null");
        if (buckets.size() >= MAX_TRACKED_TENANTS && !buckets.containsKey(tenantId)) {
            return false; // Bound memory against spoofed X-Tenant-Id floods
        }
        Bucket bucket = buckets.computeIfAbsent(tenantId, k -> new Bucket(capacity, clock.instant()));
        return bucket.tryConsume(capacity, refillPeriod, clock.instant());
    }

    public long retryAfterSeconds() {
        return Math.max(1L, refillPeriod.toSeconds() / Math.max(1L, capacity));
    }

    private static final class Bucket {
        private double tokens;
        private Instant lastRefill;

        private Bucket(long capacity, Instant now) {
            this.tokens = capacity;
            this.lastRefill = now;
        }

        private synchronized boolean tryConsume(long capacity, Duration refillPeriod, Instant now) {
            refill(capacity, refillPeriod, now);
            if (tokens >= 1.0) {
                tokens -= 1.0;
                return true;
            }
            return false;
        }

        private void refill(long capacity, Duration refillPeriod, Instant now) {
            long elapsedNanos = Duration.between(lastRefill, now).toNanos();
            if (elapsedNanos <= 0) {
                return;
            }
            double tokensToAdd = ((double) elapsedNanos / refillPeriod.toNanos()) * capacity;
            if (tokensToAdd > 0) {
                tokens = Math.min(capacity, tokens + tokensToAdd);
                lastRefill = now;
            }
        }
    }
}
