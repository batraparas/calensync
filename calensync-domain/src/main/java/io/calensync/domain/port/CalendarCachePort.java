package io.calensync.domain.port;

import io.calensync.domain.model.BusinessDayWindow;
import io.calensync.domain.model.VersionedCacheKey;

import java.util.Optional;

public interface CalendarCachePort {

    Optional<BusinessDayWindow> get(VersionedCacheKey key);

    void put(VersionedCacheKey key, BusinessDayWindow value);
}
