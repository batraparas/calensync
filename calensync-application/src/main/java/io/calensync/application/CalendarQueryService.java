package io.calensync.application;

import io.calensync.domain.engine.CalendarEngine;
import io.calensync.domain.model.BusinessDayWindow;
import io.calensync.domain.model.CalendarDiff;
import io.calensync.domain.model.CalendarRevision;
import io.calensync.domain.model.CorridorDefinition;
import io.calensync.domain.model.CutOffCheckResult;
import io.calensync.domain.model.DatasetKey;
import io.calensync.domain.model.TenantId;
import io.calensync.domain.model.ValueDateResult;
import io.calensync.domain.model.VersionHash;
import io.calensync.domain.model.VersionedCacheKey;
import io.calensync.domain.port.CalendarCachePort;
import io.calensync.domain.port.CalendarRevisionRepository;
import io.calensync.domain.port.DomainEvent;
import io.calensync.domain.port.EventPublisherPort;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Primary application use-case service coordinating the pure domain engine,
 * immutable snapshot repository, versioned cache-aside lookups, and single-flight protection.
 */
public class CalendarQueryService {

    private record SeriesKey(TenantId tenantId, DatasetKey datasetKey) {
    }

    private final CalendarEngine engine;
    private final CalendarRevisionRepository repository;
    private final CalendarCachePort cache;
    private final EventPublisherPort eventPublisher;
    private final ConcurrentHashMap<String, ReentrantLock> inFlightLocks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<SeriesKey, CalendarRevision> activeRevisionCache = new ConcurrentHashMap<>();

    public CalendarQueryService(
            CalendarEngine engine,
            CalendarRevisionRepository repository,
            CalendarCachePort cache,
            EventPublisherPort eventPublisher
    ) {
        this.engine = Objects.requireNonNull(engine, "engine must not be null");
        this.repository = Objects.requireNonNull(repository, "repository must not be null");
        this.cache = Objects.requireNonNull(cache, "cache must not be null");
        this.eventPublisher = Objects.requireNonNull(eventPublisher, "eventPublisher must not be null");
    }

    public CalendarRevision registerRevision(CalendarRevision revision) {
        Objects.requireNonNull(revision, "revision must not be null");
        Optional<CalendarRevision> previous = repository.findActive(revision.tenantId(), revision.datasetKey());
        CalendarRevision saved = repository.save(revision);
        activeRevisionCache.put(new SeriesKey(saved.tenantId(), saved.datasetKey()), saved);
        eventPublisher.publish(new DomainEvent.RevisionActivatedEvent(
                saved.tenantId(),
                saved.datasetKey(),
                previous.map(CalendarRevision::versionHash).orElse(null),
                saved.versionHash(),
                Instant.now()
        ));
        return saved;
    }

    public CalendarRevision getActiveRevision(TenantId tenantId, DatasetKey datasetKey) {
        SeriesKey seriesKey = new SeriesKey(tenantId, datasetKey);
        CalendarRevision cached = activeRevisionCache.get(seriesKey);
        if (cached != null) {
            return cached;
        }
        CalendarRevision loaded = repository.findActive(tenantId, datasetKey)
                .orElseThrow(() -> new CalendarNotFoundException(tenantId, datasetKey));
        activeRevisionCache.put(seriesKey, loaded);
        return loaded;
    }

    public BusinessDayWindow getDayWindow(TenantId tenantId, DatasetKey datasetKey, LocalDate date) {
        CalendarRevision revision = getActiveRevision(tenantId, datasetKey);
        VersionedCacheKey key = VersionedCacheKey.of(tenantId, datasetKey, revision.versionHash(), date);

        Optional<BusinessDayWindow> cached = cache.get(key);
        if (cached.isPresent()) {
            return cached.get();
        }

        // Single-flight stampede protection per versioned key using ReentrantLock (no Java 21 VT pinning).
        String keyStr = key.asString();
        ReentrantLock lock = inFlightLocks.computeIfAbsent(keyStr, k -> new ReentrantLock());
        lock.lock();
        try {
            return cache.get(key).orElseGet(() -> {
                BusinessDayWindow computed = engine.materializeDay(revision, date);
                cache.put(key, computed);
                return computed;
            });
        } finally {
            lock.unlock();
            if (!lock.hasQueuedThreads()) {
                inFlightLocks.remove(keyStr, lock);
            }
        }
    }

    public CutOffCheckResult checkCutOff(TenantId tenantId, DatasetKey datasetKey, Instant at) {
        CalendarRevision revision = getActiveRevision(tenantId, datasetKey);
        return engine.checkCutOff(revision, at);
    }

    public ValueDateResult earliestValueDate(TenantId tenantId, CorridorDefinition corridor, Instant submittedAt) {
        CalendarRevision source = getActiveRevision(tenantId, corridor.sourceCalendar());
        CalendarRevision target = getActiveRevision(tenantId, corridor.targetCalendar());
        return engine.earliestValueDate(source, target, corridor, submittedAt);
    }

    public CalendarDiff explainDiff(
            TenantId tenantId,
            DatasetKey datasetKey,
            VersionHash fromVersion,
            VersionHash toVersion
    ) {
        CalendarRevision prev = repository.findByVersion(tenantId, datasetKey, fromVersion)
                .orElseThrow(() -> new CalendarNotFoundException(tenantId, datasetKey));
        CalendarRevision curr = repository.findByVersion(tenantId, datasetKey, toVersion)
                .orElseThrow(() -> new CalendarNotFoundException(tenantId, datasetKey));
        return engine.diff(prev, curr);
    }
}
