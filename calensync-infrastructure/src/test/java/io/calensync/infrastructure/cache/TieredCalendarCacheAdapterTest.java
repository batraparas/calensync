package io.calensync.infrastructure.cache;

import io.calensync.domain.model.BusinessDayWindow;
import io.calensync.domain.model.DatasetKey;
import io.calensync.domain.model.DayType;
import io.calensync.domain.model.TenantId;
import io.calensync.domain.model.VersionHash;
import io.calensync.domain.model.VersionedCacheKey;
import io.calensync.domain.port.CalendarCachePort;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TieredCalendarCacheAdapterTest {

    private static CalendarCachePort mapCache(Map<String, BusinessDayWindow> backing) {
        return new CalendarCachePort() {
            @Override public Optional<BusinessDayWindow> get(VersionedCacheKey key) { return Optional.ofNullable(backing.get(key.asString())); }
            @Override public void put(VersionedCacheKey key, BusinessDayWindow value) { backing.put(key.asString(), value); }
        };
    }

    @Test
    void promotesL2HitIntoL1AndWritesThroughBothTiers() {
        CaffeineCalendarCacheAdapter l1 = new CaffeineCalendarCacheAdapter(100, Duration.ofMinutes(5));
        Map<String, BusinessDayWindow> l2Backing = new ConcurrentHashMap<>();
        TieredCalendarCacheAdapter tiered = new TieredCalendarCacheAdapter(l1, mapCache(l2Backing));

        VersionedCacheKey key = VersionedCacheKey.of(
                TenantId.of("default"), DatasetKey.of("TARGET2-EUR"), VersionHash.of("v1"), LocalDate.of(2026, 12, 23)
        );
        BusinessDayWindow value = new BusinessDayWindow(
                LocalDate.of(2026, 12, 23), true, DayType.BUSINESS_DAY, LocalTime.of(17, 0), null
        );

        // Full miss
        assertTrue(tiered.get(key).isEmpty());
        assertEquals(1, tiered.missCount());

        // Seed only L2 to simulate warm replica hit
        l2Backing.put(key.asString(), value);
        assertEquals(value, tiered.get(key).orElseThrow());
        assertEquals(1, tiered.l2HitCount());

        // Next lookup hits L1 directly (promoted)
        assertEquals(value, tiered.get(key).orElseThrow());
        assertEquals(1, tiered.l1HitCount());

        // Write-through populates both tiers
        VersionedCacheKey key2 = VersionedCacheKey.of(
                TenantId.of("default"), DatasetKey.of("TARGET2-EUR"), VersionHash.of("v2"), LocalDate.of(2026, 12, 24)
        );
        tiered.put(key2, value);
        assertTrue(l1.get(key2).isPresent());
        assertTrue(l2Backing.containsKey(key2.asString()));
    }
}
