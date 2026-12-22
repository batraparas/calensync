package io.calensync.infrastructure.cache;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.calensync.domain.model.BusinessDayWindow;
import io.calensync.domain.model.VersionedCacheKey;
import io.calensync.domain.port.CalendarCachePort;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

/**
 * Distributed L2 cache backed by Redis using immutable versioned keys and JSON serialization.
 */
public class RedisCalendarCacheAdapter implements CalendarCachePort {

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
        String raw = redis.opsForValue().get(key.asString());
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(mapper.readValue(raw, BusinessDayWindow.class));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to deserialize cached value for key=" + key, ex);
        }
    }

    @Override
    public void put(VersionedCacheKey key, BusinessDayWindow value) {
        try {
            String json = mapper.writeValueAsString(value);
            redis.opsForValue().set(key.asString(), json, ttl);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize value for key=" + key, ex);
        }
    }
}
