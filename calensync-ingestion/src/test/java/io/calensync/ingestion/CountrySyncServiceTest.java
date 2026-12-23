package io.calensync.ingestion;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CountrySyncServiceTest {

    @Test
    void validatesConfigurableYearsAheadHorizon() {
        assertEquals(5, CountrySyncService.DEFAULT_YEARS_AHEAD);
        assertEquals(5, CountrySyncService.validateYearsAhead(5));
        assertEquals(1, CountrySyncService.validateYearsAhead(1));
        assertEquals(20, CountrySyncService.validateYearsAhead(20));

        assertThrows(IllegalArgumentException.class, () -> CountrySyncService.validateYearsAhead(0));
        assertThrows(IllegalArgumentException.class, () -> CountrySyncService.validateYearsAhead(-3));
        assertThrows(IllegalArgumentException.class, () -> CountrySyncService.validateYearsAhead(21));
    }
}
