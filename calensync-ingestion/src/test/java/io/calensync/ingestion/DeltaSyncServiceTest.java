package io.calensync.ingestion;

import io.calensync.application.CalendarQueryService;
import io.calensync.domain.engine.CalendarEngine;
import io.calensync.domain.model.CalendarRevision;
import io.calensync.domain.model.CutOffRule;
import io.calensync.domain.model.DatasetKey;
import io.calensync.domain.model.TenantId;
import io.calensync.domain.model.VersionHash;
import io.calensync.domain.port.CalendarCachePort;
import io.calensync.domain.port.CalendarRevisionRepository;
import io.calensync.domain.port.DomainEvent;
import io.calensync.domain.port.EventPublisherPort;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DeltaSyncServiceTest {

    private static final TenantId TENANT = TenantId.of("acme");
    private static final DatasetKey DATASET = DatasetKey.of("TARGET2-EUR");

    private CalendarRevision rev(String version) {
        return new CalendarRevision(
                TENANT,
                DATASET,
                VersionHash.of(version),
                Instant.parse("2026-01-01T00:00:00Z"),
                null,
                Set.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY),
                CutOffRule.of(ZoneId.of("Europe/Berlin"), LocalTime.of(17, 0)),
                Map.of(),
                "\"etag-" + version + "\""
        );
    }

    private CalendarQueryService stubQueryService(List<DomainEvent> events) {
        CalendarRevisionRepository repo = new CalendarRevisionRepository() {
            private CalendarRevision latest;
            @Override public CalendarRevision save(CalendarRevision r) { latest = r; return r; }
            @Override public Optional<CalendarRevision> findActive(TenantId t, DatasetKey d) { return Optional.ofNullable(latest); }
            @Override public Optional<CalendarRevision> findAsOf(TenantId t, DatasetKey d, Instant asOf) { return Optional.ofNullable(latest); }
            @Override public Optional<CalendarRevision> findByVersion(TenantId t, DatasetKey d, VersionHash v) { return Optional.ofNullable(latest); }
        };
        CalendarCachePort noOpCache = new CalendarCachePort() {
            @Override public Optional<io.calensync.domain.model.BusinessDayWindow> get(io.calensync.domain.model.VersionedCacheKey k) { return Optional.empty(); }
            @Override public void put(io.calensync.domain.model.VersionedCacheKey k, io.calensync.domain.model.BusinessDayWindow v) {}
        };
        EventPublisherPort publisher = events::add;
        return new CalendarQueryService(new CalendarEngine(), repo, noOpCache, publisher);
    }

    @Test
    void appliesNewPayloadThenSkipsSameHashAnd304() {
        List<DomainEvent> events = new ArrayList<>();
        DeltaSyncService service = new DeltaSyncService(
                stubQueryService(events),
                new InMemoryIngestionLock(),
                new InMemoryDeadLetterQueue()
        );

        SourceConnector payloadV1 = new SourceConnector() {
            @Override public String sourceName() { return "mock-ecb"; }
            @Override public FetchResponse fetch(FetchRequest req) {
                return new Payload("{\"version\":1}", "\"e1\"", Instant.parse("2026-01-01T00:00:00Z"), rev("v1"));
            }
        };
        SourceConnector notModified = new SourceConnector() {
            @Override public String sourceName() { return "mock-ecb"; }
            @Override public FetchResponse fetch(FetchRequest req) {
                return new NotModified("\"e1\"");
            }
        };

        assertEquals(DeltaSyncService.SyncOutcome.APPLIED, service.sync(TENANT, DATASET, payloadV1).outcome());
        assertEquals(DeltaSyncService.SyncOutcome.SKIPPED_SAME_HASH, service.sync(TENANT, DATASET, payloadV1).outcome());
        assertEquals(DeltaSyncService.SyncOutcome.SKIPPED_NOT_MODIFIED, service.sync(TENANT, DATASET, notModified).outcome());

        assertEquals(1, service.appliedCount());
        assertEquals(2, service.deltaSkipCount());
        assertEquals(1, events.size());
    }

    @Test
    void skipsWhenDistributedLockIsHeld() {
        InMemoryIngestionLock lock = new InMemoryIngestionLock();
        lock.tryAcquire(IngestionLockPort.keyFor(TENANT, DATASET));

        DeltaSyncService service = new DeltaSyncService(stubQueryService(new ArrayList<>()), lock, new InMemoryDeadLetterQueue());
        SourceConnector unused = new SourceConnector() {
            @Override public String sourceName() { return "mock"; }
            @Override public FetchResponse fetch(FetchRequest req) { throw new AssertionError("should not be called"); }
        };

        assertEquals(DeltaSyncService.SyncOutcome.SKIPPED_LOCKED, service.sync(TENANT, DATASET, unused).outcome());
    }

    @Test
    void routesMalformedPayloadToDlq() {
        InMemoryDeadLetterQueue dlq = new InMemoryDeadLetterQueue();
        DeltaSyncService service = new DeltaSyncService(stubQueryService(new ArrayList<>()), new InMemoryIngestionLock(), dlq);

        SourceConnector broken = new SourceConnector() {
            @Override public String sourceName() { return "mock-broken"; }
            @Override public FetchResponse fetch(FetchRequest req) {
                return new Malformed("{not-json", "schema drift: missing holidays array");
            }
        };

        assertEquals(DeltaSyncService.SyncOutcome.ROUTED_TO_DLQ, service.sync(TENANT, DATASET, broken).outcome());
        assertEquals(1, service.dlqCount());
        assertEquals(1, dlq.findAll().size());
        assertEquals("schema drift: missing holidays array", dlq.findAll().getFirst().errorReason());
    }
}
