package io.calensync.infrastructure.events;

import io.calensync.domain.port.DomainEvent;
import io.calensync.domain.port.EventPublisherPort;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Transactional Outbox adapter recording domain events durably before asynchronous relay.
 */
public class InMemoryOutboxEventPublisher implements EventPublisherPort {

    public record OutboxRecord(UUID id, DomainEvent event, Instant createdAt, Instant publishedAt) {
        public OutboxRecord markPublished(Instant at) {
            return new OutboxRecord(id, event, createdAt, at);
        }
    }

    private final CopyOnWriteArrayList<OutboxRecord> records = new CopyOnWriteArrayList<>();

    @Override
    public void publish(DomainEvent event) {
        records.add(new OutboxRecord(UUID.randomUUID(), event, Instant.now(), null));
    }

    public List<OutboxRecord> findUnpublished() {
        return records.stream().filter(r -> r.publishedAt() == null).toList();
    }

    public int markAllPublished(Instant at) {
        int count = 0;
        for (int i = 0; i < records.size(); i++) {
            OutboxRecord r = records.get(i);
            if (r.publishedAt() == null) {
                records.set(i, r.markPublished(at));
                count++;
            }
        }
        return count;
    }
}
