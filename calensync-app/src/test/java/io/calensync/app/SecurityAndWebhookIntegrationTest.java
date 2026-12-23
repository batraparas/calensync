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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityAndWebhookIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void responseIncludesOwaspSecurityHeaders() throws Exception {
        mockMvc.perform(get("/api/v1/calendars/TARGET2-EUR/days/2026-12-25"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'"))
                .andExpect(header().exists("Strict-Transport-Security"));
    }

    @Test
    void adminEndpointRejectsMissingKeyAndAllowsValidKey() throws Exception {
        mockMvc.perform(get("/api/v1/admin/sync/stats"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Unauthorized"));

        mockMvc.perform(get("/api/v1/admin/sync/stats")
                        .header(AdminAuthFilter.ADMIN_KEY_HEADER, "dev-admin-key-change-me"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.dlqCount").value(0))
                .andExpect(jsonPath("$.defaultYearsAhead").value(5));
    }

    @Test
    void webhookVerifiesHmacSignature() throws Exception {
        String payload = "{\"dataset\":\"TARGET2-EUR\",\"version\":\"2026-v2\"}";
        String validSig = HmacSignatureVerifier.sign("dev-webhook-secret-change-me", payload);

        // Missing signature -> 401
        mockMvc.perform(post("/api/v1/webhooks/calendars/TARGET2-EUR")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Invalid Webhook Signature"));

        // Valid signature -> 202 Accepted
        mockMvc.perform(post("/api/v1/webhooks/calendars/TARGET2-EUR")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(WebhookController.SIGNATURE_HEADER, validSig)
                        .content(payload))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.payloadSha256").isNotEmpty());
    }
}
