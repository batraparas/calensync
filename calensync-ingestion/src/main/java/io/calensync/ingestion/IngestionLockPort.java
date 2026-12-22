package io.calensync.ingestion;

import io.calensync.domain.model.DatasetKey;
import io.calensync.domain.model.TenantId;

/**
 * Distributed lock port (e.g., PostgreSQL advisory lock / ShedLock) preventing duplicate upstream polls.
 */
public interface IngestionLockPort {

    boolean tryAcquire(String lockKey);

    void release(String lockKey);

    static String keyFor(TenantId tenantId, DatasetKey datasetKey) {
        return "ingest:" + tenantId.value() + ":" + datasetKey.value();
    }
}
