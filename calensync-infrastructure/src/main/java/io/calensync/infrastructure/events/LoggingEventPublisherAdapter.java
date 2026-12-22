package io.calensync.infrastructure.events;

import io.calensync.domain.port.DomainEvent;
import io.calensync.domain.port.EventPublisherPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LoggingEventPublisherAdapter implements EventPublisherPort {

    private static final Logger log = LoggerFactory.getLogger(LoggingEventPublisherAdapter.class);

    @Override
    public void publish(DomainEvent event) {
        log.info("domain_event={} tenant={} occurredAt={}", event.getClass().getSimpleName(), event.tenantId(), event.occurredAt());
    }
}
