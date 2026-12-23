package io.calensync.infrastructure.persistence;

import io.calensync.domain.model.CalendarRevision;
import io.calensync.domain.model.DatasetKey;
import io.calensync.domain.model.TenantId;
import io.calensync.domain.model.VersionHash;
import io.calensync.domain.port.CalendarRevisionRepository;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Thread-safe immutable snapshot repository for local/Docker-free execution and fast unit tests.
 */
public class InMemoryCalendarRevisionRepository implements CalendarRevisionRepository {

    private record SeriesKey(TenantId tenantId, DatasetKey datasetKey) {
    }

    private final ConcurrentHashMap<SeriesKey, CopyOnWriteArrayList<CalendarRevision>> store = new ConcurrentHashMap<>();

    @Override
    public CalendarRevision save(CalendarRevision revision) {
        SeriesKey key = new SeriesKey(revision.tenantId(), revision.datasetKey());
        store.compute(key, (k, list) -> {
            CopyOnWriteArrayList<CalendarRevision> next = list != null ? list : new CopyOnWriteArrayList<>();
            next.removeIf(existing -> existing.versionHash().equals(revision.versionHash()));
            next.add(revision);
            return next;
        });
        return revision;
    }

    @Override
    public Optional<CalendarRevision> findActive(TenantId tenantId, DatasetKey datasetKey) {
        List<CalendarRevision> revisions = store.get(new SeriesKey(tenantId, datasetKey));
        if (revisions == null || revisions.isEmpty()) {
            return Optional.empty();
        }
        return revisions.stream()
                .max(Comparator.comparing(CalendarRevision::effectiveFrom));
    }

    @Override
    public Optional<CalendarRevision> findAsOf(TenantId tenantId, DatasetKey datasetKey, Instant asOf) {
        List<CalendarRevision> revisions = store.get(new SeriesKey(tenantId, datasetKey));
        if (revisions == null || revisions.isEmpty()) {
            return Optional.empty();
        }
        return revisions.stream()
                .filter(rev -> rev.isEffectiveAt(asOf))
                .max(Comparator.comparing(CalendarRevision::effectiveFrom));
    }

    @Override
    public Optional<CalendarRevision> findByVersion(TenantId tenantId, DatasetKey datasetKey, VersionHash versionHash) {
        List<CalendarRevision> revisions = store.get(new SeriesKey(tenantId, datasetKey));
        if (revisions == null || revisions.isEmpty()) {
            return Optional.empty();
        }
        return revisions.stream()
                .filter(rev -> rev.versionHash().equals(versionHash))
                .findFirst();
    }
}
