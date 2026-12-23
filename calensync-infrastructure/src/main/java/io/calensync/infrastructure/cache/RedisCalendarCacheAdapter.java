package io.calensync.infrastructure.cache;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.calensync.domain.model.BusinessDayWindow;
import io.calensync.domain.model.VersionedCacheKey;
import io.calensync.domain.port.CalendarCachePort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

/**
 * Distributed L2 cache backed by Redis using immutable versioned keys and JSON serialization.
 */
public class RedisCalendarCacheAdapter implements CalendarCachePort {

    private static final Logger log = LoggerFactory.getLogger(RedisCalendarCacheAdapter.class);

    private final StringRedisTemplate redis;
    private final Duration ttl;
    private final ObjectMapper mapper;

    public RedisCalendarCacheAdapter(StringRedisTemplate redis, Duration ttl) {
        this.redis = Objects.requireNonNull(redis, "redis must not be null");
        this.ttl = Objects.requireNonNull(ttl, "ttl must not be null");
        this.mapper = new ObjectMapper().registerModule(new JavaTimeModule());
    }

    @Override
    public Optional<BusinessDayWindow> get(VersionedCacheKey key) {
        try {
            String raw = redis.opsForValue().get(key.asString());
            if (raw == null || raw.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(mapper.readValue(raw, BusinessDayWindow.class));
        } catch (JsonProcessingException ex) {
            log.warn("redis_cache_corrupt key={} error={}", key, ex.getMessage());
            return Optional.empty();
        } catch (RuntimeException ex) {
            log.warn("redis_cache_get_failed key={} error={}", key, ex.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public void put(VersionedCacheKey key, BusinessDayWindow value) {
        try {
            String json = mapper.writeValueAsString(value);
            redis.opsForValue().set(key.asString(), json, ttl);
        } catch (JsonProcessingException | RuntimeException ex) {
            log.warn("redis_cache_put_failed key={} error={}", key, ex.getMessage());
        }
    }
}
