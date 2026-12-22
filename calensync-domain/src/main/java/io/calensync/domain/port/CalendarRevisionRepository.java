package io.calensync.domain.port;

import io.calensync.domain.model.CalendarRevision;
import io.calensync.domain.model.DatasetKey;
import io.calensync.domain.model.TenantId;
import io.calensync.domain.model.VersionHash;

import java.time.Instant;
import java.util.Optional;

public interface CalendarRevisionRepository {

    CalendarRevision save(CalendarRevision revision);

    Optional<CalendarRevision> findActive(TenantId tenantId, DatasetKey datasetKey);

    Optional<CalendarRevision> findAsOf(TenantId tenantId, DatasetKey datasetKey, Instant asOf);

    Optional<CalendarRevision> findByVersion(TenantId tenantId, DatasetKey datasetKey, VersionHash versionHash);
}
