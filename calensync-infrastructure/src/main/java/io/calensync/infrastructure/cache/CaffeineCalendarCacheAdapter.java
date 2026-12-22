package io.calensync.infrastructure.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.stats.CacheStats;
import io.calensync.domain.model.BusinessDayWindow;
import io.calensync.domain.model.VersionedCacheKey;
import io.calensync.domain.port.CalendarCachePort;

import java.time.Duration;
import java.util.Optional;

/**
 * In-process L1 cache backed by Caffeine using immutable versioned keys.
 */
public class CaffeineCalendarCacheAdapter implements CalendarCachePort {

    private final Cache<String, BusinessDayWindow> cache;

    public CaffeineCalendarCacheAdapter(long maxSize, Duration ttl) {
        this.cache = Caffeine.newBuilder()
                .maximumSize(maxSize)
                .expireAfterWrite(ttl)
                .recordStats()
                .build();
    }

    @Override
    public Optional<BusinessDayWindow> get(VersionedCacheKey key) {
        return Optional.ofNullable(cache.getIfPresent(key.asString()));
    }

    @Override
    public void put(VersionedCacheKey key, BusinessDayWindow value) {
        cache.put(key.asString(), value);
    }

    public CacheStats stats() {
        return cache.stats();
    }
}
