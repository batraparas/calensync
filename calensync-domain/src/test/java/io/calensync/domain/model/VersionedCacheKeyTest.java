package io.calensync.domain.model;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class VersionedCacheKeyTest {

    @Test
    void formatsVersionedCacheKeyDeterministically() {
        VersionedCacheKey key = VersionedCacheKey.of(
                TenantId.of("Acme-Bank"),
                DatasetKey.of("target2-eur"),
                VersionHash.of("sha256abc"),
                LocalDate.of(2026, 12, 23)
        );
        assertEquals("calensync:acme-bank:TARGET2-EUR:sha256abc:2026-12-23", key.asString());
    }

    @Test
    void rejectsColonDelimiterInjection() {
        assertThrows(IllegalArgumentException.class, () -> TenantId.of("acme:evil"));
        assertThrows(IllegalArgumentException.class, () -> DatasetKey.of("target2:eur"));
        assertThrows(IllegalArgumentException.class, () -> VersionHash.of("v1:latest"));
    }
}
