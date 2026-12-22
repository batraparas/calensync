package io.calensync.app;

import io.calensync.domain.model.CutOffCheckResult;
import io.calensync.domain.model.ValueDateResult;
import io.calensync.infrastructure.cache.CaffeineCalendarCacheAdapter;
import io.calensync.mcp.CalenSyncMcpTools;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CalenSyncApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CaffeineCalendarCacheAdapter cacheAdapter;

    @Autowired
    private CalenSyncMcpTools mcpTools;

    @Test
    void getDayReturnsETagSupports304AndPopulatesL1Cache() throws Exception {
        long hitsBefore = cacheAdapter.stats().hitCount();

        // First call -> cache miss, 200 OK + ETag
        mockMvc.perform(get("/api/v1/calendars/TARGET2-EUR/days/2026-12-25"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, "\"target2-2026-v1\""))
                .andExpect(jsonPath("$.open").value(false))
                .andExpect(jsonPath("$.dayType").value("HOLIDAY"))
                .andExpect(jsonPath("$.note").value("Christmas Day"));

        // Second call -> L1 cache hit
        mockMvc.perform(get("/api/v1/calendars/TARGET2-EUR/days/2026-12-25"))
                .andExpect(status().isOk());
        assertTrue(cacheAdapter.stats().hitCount() > hitsBefore);

        // Conditional request -> 304 Not Modified
        mockMvc.perform(get("/api/v1/calendars/TARGET2-EUR/days/2026-12-25")
                        .header(HttpHeaders.IF_NONE_MATCH, "\"target2-2026-v1\""))
                .andExpect(status().isNotModified())
                .andExpect(header().string(HttpHeaders.ETAG, "\"target2-2026-v1\""))
                .andExpect(header().exists("X-Correlation-Id"));
    }

    @Test
    void unknownCalendarReturnsRfc7807ProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/calendars/UNKNOWN-CAL/days/2026-12-25"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Calendar Not Found"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.type").value("https://calensync.io/problems/calendar-not-found"));
    }

    @Test
    void corridorValueDateEndpointCalculatesCrossBorderSettlement() throws Exception {
        mockMvc.perform(get("/api/v1/corridors/value-date")
                        .param("source", "TARGET2-EUR")
                        .param("target", "RBI-INR")
                        .param("settlementDays", "1")
                        .param("zoneId", "Europe/Berlin")
                        .param("cutOffTime", "15:00")
                        .param("submittedAt", "2026-12-24T12:00:00Z")) // 13:00 CET, after half-day 12:00 cut-off
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rolledDueToCutOff").value(true))
                .andExpect(jsonPath("$.valueDate").value("2026-12-29"))
                .andExpect(jsonPath("$.nonBusinessDaysSkipped").value(3));
    }

    @Test
    void mcpToolsExecuteDeterministicallyUsingPrincipalTenant() {
        ValueDateResult vd = mcpTools.getEarliestValueDate(
                "TARGET2-EUR", "RBI-INR", 1, "Europe/Berlin", "15:00", "2026-12-24T12:00:00Z"
        );
        assertTrue(vd.rolledDueToCutOff());
        assertEquals("2026-12-29", vd.valueDate().toString());

        CutOffCheckResult cutOff = mcpTools.checkCorridorCutOff("TARGET2-EUR", "2026-12-25T10:00:00Z");
        assertFalse(cutOff.openNow());
    }
}
