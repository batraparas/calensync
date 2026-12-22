package io.calensync.infrastructure.cache;

import io.calensync.domain.model.BusinessDayWindow;
import io.calensync.domain.model.VersionedCacheKey;
import io.calensync.domain.port.CalendarCachePort;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Two-tier L1 (Caffeine) + L2 (Redis / distributed store) versioned cache adapter.
 * On L1 miss and L2 hit, automatically backfills L1 to keep hot lookups sub-millisecond.
 */
public class TieredCalendarCacheAdapter implements CalendarCachePort {

    private final CalendarCachePort l1;
    private final CalendarCachePort l2;
    private final AtomicLong l1Hits = new AtomicLong();
    private final AtomicLong l2Hits = new AtomicLong();
    private final AtomicLong misses = new AtomicLong();

    public TieredCalendarCacheAdapter(CalendarCachePort l1, CalendarCachePort l2) {
        this.l1 = Objects.requireNonNull(l1, "l1 must not be null");
        this.l2 = Objects.requireNonNull(l2, "l2 must not be null");
    }

    @Override
    public Optional<BusinessDayWindow> get(VersionedCacheKey key) {
        Optional<BusinessDayWindow> fromL1 = l1.get(key);
        if (fromL1.isPresent()) {
            l1Hits.incrementAndGet();
            return fromL1;
        }
        Optional<BusinessDayWindow> fromL2 = l2.get(key);
        if (fromL2.isPresent()) {
            l2Hits.incrementAndGet();
            l1.put(key, fromL2.get());
            return fromL2;
        }
        misses.incrementAndGet();
        return Optional.empty();
    }

    @Override
    public void put(VersionedCacheKey key, BusinessDayWindow value) {
        l1.put(key, value);
        l2.put(key, value);
    }

    public long l1HitCount() {
        return l1Hits.get();
    }

    public long l2HitCount() {
        return l2Hits.get();
    }

    public long missCount() {
        return misses.get();
    }
}
