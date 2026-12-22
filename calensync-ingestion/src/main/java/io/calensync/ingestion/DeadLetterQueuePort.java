package io.calensync.ingestion;

import io.calensync.domain.model.DatasetKey;
import io.calensync.domain.model.TenantId;

import java.time.Instant;
import java.util.List;

public interface DeadLetterQueuePort {

    void record(DeadLetterEntry entry);

    List<DeadLetterEntry> findAll();

    record DeadLetterEntry(
            TenantId tenantId,
            DatasetKey datasetKey,
            String sourceName,
            String rawPayload,
            String errorReason,
            Instant receivedAt
    ) {
    }
}
