package io.calensync.ingestion;

import io.calensync.domain.model.CalendarRevision;
import io.calensync.domain.model.DatasetKey;
import io.calensync.domain.model.TenantId;

import java.time.Instant;
import java.util.Objects;

/**
 * Pluggable ingestion SPI for REST, webhook, or file-based schedule sources.
 */
public interface SourceConnector {

    String sourceName();

    FetchResponse fetch(FetchRequest request);

    record FetchRequest(
            TenantId tenantId,
            DatasetKey datasetKey,
            String ifNoneMatchEtag,
            Instant ifModifiedSince
    ) {
        public FetchRequest {
            Objects.requireNonNull(tenantId, "tenantId must not be null");
            Objects.requireNonNull(datasetKey, "datasetKey must not be null");
        }
    }

    sealed interface FetchResponse permits NotModified, Payload, Malformed {
    }

    record NotModified(String etag) implements FetchResponse {
    }

    record Payload(
            String rawJson,
            String etag,
            Instant lastModified,
            CalendarRevision revision
    ) implements FetchResponse {
        public Payload {
            Objects.requireNonNull(rawJson, "rawJson must not be null");
            Objects.requireNonNull(revision, "revision must not be null");
        }
    }

    record Malformed(String rawPayload, String errorReason) implements FetchResponse {
        public Malformed {
            Objects.requireNonNull(rawPayload, "rawPayload must not be null");
            Objects.requireNonNull(errorReason, "errorReason must not be null");
        }
    }
}
