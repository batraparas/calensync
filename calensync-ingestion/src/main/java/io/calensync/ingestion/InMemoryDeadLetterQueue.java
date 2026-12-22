package io.calensync.ingestion;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class InMemoryDeadLetterQueue implements DeadLetterQueuePort {

    private final CopyOnWriteArrayList<DeadLetterEntry> entries = new CopyOnWriteArrayList<>();

    @Override
    public void record(DeadLetterEntry entry) {
        entries.add(entry);
    }

    @Override
    public List<DeadLetterEntry> findAll() {
        return List.copyOf(entries);
    }
}
