package io.calensync.ingestion;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryIngestionLock implements IngestionLockPort {

    private final Set<String> activeLocks = ConcurrentHashMap.newKeySet();

    @Override
    public boolean tryAcquire(String lockKey) {
        return activeLocks.add(lockKey);
    }

    @Override
    public void release(String lockKey) {
        activeLocks.remove(lockKey);
    }
}
