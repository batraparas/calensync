package io.calensync.domain.port;

public interface EventPublisherPort {

    void publish(DomainEvent event);
}
