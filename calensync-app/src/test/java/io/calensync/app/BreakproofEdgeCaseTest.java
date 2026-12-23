package io.calensync.app;

import io.calensync.ingestion.HmacSignatureVerifier;
import io.calensync.readapi.AdminAuthFilter;
import io.calensync.readapi.WebhookController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class BreakproofEdgeCaseTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void rejectsColonDelimiterInjectionInTenantAndDataset() throws Exception {
        mockMvc.perform(get("/api/v1/calendars/TARGET2-EUR/days/2026-12-25")
                        .header("X-Tenant-Id", "acme:evil"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/calendars/TARGET2:EUR/days/2026-12-25"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsInvalidDateFormat() throws Exception {
        mockMvc.perform(get("/api/v1/calendars/TARGET2-EUR/days/not-a-date"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsWrongAdminKeyAndTamperedWebhook() throws Exception {
        mockMvc.perform(get("/api/v1/admin/sync/stats")
                        .header(AdminAuthFilter.ADMIN_KEY_HEADER, "wrong-key"))
                .andExpect(status().isUnauthorized());

        String payload = "{\"dataset\":\"TARGET2-EUR\",\"version\":\"v99\"}";
        String sigForOriginal = HmacSignatureVerifier.sign("dev-webhook-secret-change-me", payload);

        mockMvc.perform(post("/api/v1/webhooks/calendars/TARGET2-EUR")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(WebhookController.SIGNATURE_HEADER, sigForOriginal)
                        .content(payload + " "))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void corsPreflightAllowsConfiguredUiOrigin() throws Exception {
        mockMvc.perform(options("/api/v1/calendars/TARGET2-EUR/days/2026-12-25")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
    }

    @Test
    void prometheusEndpointExposesCalensyncMetrics() throws Exception {
        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("calensync_cache_l1_hits")));
    }
}
