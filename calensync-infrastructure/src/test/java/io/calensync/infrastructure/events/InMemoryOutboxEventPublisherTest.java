package io.calensync.infrastructure.events;

import io.calensync.domain.model.DatasetKey;
import io.calensync.domain.model.TenantId;
import io.calensync.domain.model.VersionHash;
import io.calensync.domain.port.DomainEvent;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemoryOutboxEventPublisherTest {

    @Test
    void recordsUnpublishedEventsAndMarksThemPublished() {
        InMemoryOutboxEventPublisher outbox = new InMemoryOutboxEventPublisher();
        outbox.publish(new DomainEvent.RevisionActivatedEvent(
                TenantId.of("default"),
                DatasetKey.of("TARGET2-EUR"),
                null,
                VersionHash.of("v1"),
                Instant.now()
        ));

        assertEquals(1, outbox.findUnpublished().size());
        assertEquals(1, outbox.markAllPublished(Instant.now()));
        assertTrue(outbox.findUnpublished().isEmpty());
    }
}
