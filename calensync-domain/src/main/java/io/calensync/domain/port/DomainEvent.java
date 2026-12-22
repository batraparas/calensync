package io.calensync.domain.port;

import io.calensync.domain.model.DatasetKey;
import io.calensync.domain.model.TenantId;
import io.calensync.domain.model.VersionHash;

import java.time.Instant;

public sealed interface DomainEvent permits DomainEvent.RevisionActivatedEvent {

    TenantId tenantId();

    Instant occurredAt();

    record RevisionActivatedEvent(
            TenantId tenantId,
            DatasetKey datasetKey,
            VersionHash previousVersion,
            VersionHash newVersion,
            Instant occurredAt
    ) implements DomainEvent {
    }
}
