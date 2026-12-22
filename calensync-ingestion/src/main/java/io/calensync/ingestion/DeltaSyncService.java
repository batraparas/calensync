package io.calensync.ingestion;

import io.calensync.application.CalendarQueryService;
import io.calensync.domain.model.DatasetKey;
import io.calensync.domain.model.TenantId;
import io.calensync.domain.model.VersionHash;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Incremental delta-sync pipeline:
 * - Distributed lock guard against concurrent upstream polling
 * - ETag / If-None-Match short-circuiting (304 Not Modified)
 * - SHA-256 payload hashing to skip unchanged writes
 * - DLQ routing for malformed payloads
 */
public class DeltaSyncService {

    public enum SyncOutcome {
        APPLIED,
        SKIPPED_NOT_MODIFIED,
        SKIPPED_SAME_HASH,
        SKIPPED_LOCKED,
        ROUTED_TO_DLQ
    }

    public record SyncResult(SyncOutcome outcome, VersionHash versionHash, String payloadSha256, String detail) {
    }

    private record CursorKey(TenantId tenantId, DatasetKey datasetKey) {
    }

    private record SyncCursor(String etag, Instant lastModified, String payloadSha256) {
    }

    private final CalendarQueryService queryService;
    private final IngestionLockPort lockPort;
    private final DeadLetterQueuePort dlqPort;
    private final ConcurrentHashMap<CursorKey, SyncCursor> cursors = new ConcurrentHashMap<>();
    private final AtomicLong deltaSkips = new AtomicLong();
    private final AtomicLong appliedCount = new AtomicLong();
    private final AtomicLong dlqCount = new AtomicLong();

    public DeltaSyncService(
            CalendarQueryService queryService,
            IngestionLockPort lockPort,
            DeadLetterQueuePort dlqPort
    ) {
        this.queryService = Objects.requireNonNull(queryService, "queryService must not be null");
        this.lockPort = Objects.requireNonNull(lockPort, "lockPort must not be null");
        this.dlqPort = Objects.requireNonNull(dlqPort, "dlqPort must not be null");
    }

    public SyncResult sync(TenantId tenantId, DatasetKey datasetKey, SourceConnector connector) {
        String lockKey = IngestionLockPort.keyFor(tenantId, datasetKey);
        if (!lockPort.tryAcquire(lockKey)) {
            return new SyncResult(SyncOutcome.SKIPPED_LOCKED, null, null, "Sync already in progress on another worker");
        }

        try {
            CursorKey cursorKey = new CursorKey(tenantId, datasetKey);
            SyncCursor cursor = cursors.get(cursorKey);
            SourceConnector.FetchRequest request = new SourceConnector.FetchRequest(
                    tenantId,
                    datasetKey,
                    cursor != null ? cursor.etag() : null,
                    cursor != null ? cursor.lastModified() : null
            );

            SourceConnector.FetchResponse response = connector.fetch(request);
            return switch (response) {
                case SourceConnector.NotModified nm -> {
                    deltaSkips.incrementAndGet();
                    yield new SyncResult(SyncOutcome.SKIPPED_NOT_MODIFIED, null, cursor != null ? cursor.payloadSha256() : null, "Upstream returned 304 Not Modified");
                }
                case SourceConnector.Malformed m -> {
                    dlqCount.incrementAndGet();
                    dlqPort.record(new DeadLetterQueuePort.DeadLetterEntry(
                            tenantId, datasetKey, connector.sourceName(), m.rawPayload(), m.errorReason(), Instant.now()
                    ));
                    yield new SyncResult(SyncOutcome.ROUTED_TO_DLQ, null, null, m.errorReason());
                }
                case SourceConnector.Payload p -> {
                    String sha256 = sha256Hex(p.rawJson());
                    if (cursor != null && sha256.equals(cursor.payloadSha256())) {
                        deltaSkips.incrementAndGet();
                        yield new SyncResult(SyncOutcome.SKIPPED_SAME_HASH, p.revision().versionHash(), sha256, "Payload SHA-256 unchanged");
                    }
                    queryService.registerRevision(p.revision());
                    cursors.put(cursorKey, new SyncCursor(p.etag(), p.lastModified(), sha256));
                    appliedCount.incrementAndGet();
                    yield new SyncResult(SyncOutcome.APPLIED, p.revision().versionHash(), sha256, "New immutable revision applied");
                }
            };
        } finally {
            lockPort.release(lockKey);
        }
    }

    public long deltaSkipCount() {
        return deltaSkips.get();
    }

    public long appliedCount() {
        return appliedCount.get();
    }

    public long dlqCount() {
        return dlqCount.get();
    }

    public double deltaSkipRatio() {
        long total = deltaSkips.get() + appliedCount.get();
        return total == 0 ? 0.0 : (double) deltaSkips.get() / total;
    }

    public static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
