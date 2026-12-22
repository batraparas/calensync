package io.calensync.domain.model;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Versioned cache key formatted as {@code calensync:{tenant}:{dataset}:{versionHash}:{date}}.
 * Embedding the immutable version hash eliminates global FLUSHALL invalidation during deploys.
 */
public record VersionedCacheKey(
        TenantId tenantId,
        DatasetKey datasetKey,
        VersionHash versionHash,
        LocalDate date
) {
    public VersionedCacheKey {
        Objects.requireNonNull(tenantId, "tenantId must not be null");
        Objects.requireNonNull(datasetKey, "datasetKey must not be null");
        Objects.requireNonNull(versionHash, "versionHash must not be null");
        Objects.requireNonNull(date, "date must not be null");
    }

    public static VersionedCacheKey of(
            TenantId tenantId,
            DatasetKey datasetKey,
            VersionHash versionHash,
            LocalDate date
    ) {
        return new VersionedCacheKey(tenantId, datasetKey, versionHash, date);
    }

    public String asString() {
        return "calensync:" + tenantId.value() + ":" + datasetKey.value() + ":" + versionHash.value() + ":" + date;
    }

    @Override
    public String toString() {
        return asString();
    }
}
