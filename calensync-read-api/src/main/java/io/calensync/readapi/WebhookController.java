package io.calensync.readapi;

import io.calensync.ingestion.DeltaSyncService;
import io.calensync.ingestion.HmacSignatureVerifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

/**
 * Inbound webhook endpoint secured by constant-time HMAC-SHA256 verification.
 */
@RestController
@RequestMapping("/api/v1/webhooks")
public class WebhookController {

    public static final String SIGNATURE_HEADER = "X-CalenSync-Signature";

    public record WebhookAck(String datasetKey, String payloadSha256, String status) {
    }

    private final String webhookSecret;

    public WebhookController(
            @Value("${calensync.security.webhook-secret:dev-webhook-secret-change-me}") String webhookSecret
    ) {
        this.webhookSecret = webhookSecret;
    }

    @PostMapping("/calendars/{datasetKey}")
    public ResponseEntity<?> receiveCalendarWebhook(
            @PathVariable String datasetKey,
            @RequestHeader(value = SIGNATURE_HEADER, required = false) String signature,
            @RequestBody String rawPayload
    ) {
        if (!HmacSignatureVerifier.verify(webhookSecret, rawPayload, signature)) {
            ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                    HttpStatus.UNAUTHORIZED,
                    "Missing or invalid X-CalenSync-Signature HMAC-SHA256 header."
            );
            problem.setType(URI.create("https://calensync.io/problems/invalid-signature"));
            problem.setTitle("Invalid Webhook Signature");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(problem);
        }
        String sha256 = DeltaSyncService.sha256Hex(rawPayload);
        return ResponseEntity.accepted().body(new WebhookAck(datasetKey, sha256, "ACCEPTED"));
    }
}
