package io.calensync.ingestion;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HmacSignatureVerifierTest {

    @Test
    void verifiesValidSignatureAndRejectsTamperedOrMissing() {
        String secret = "super-secret-webhook-key";
        String payload = "{\"dataset\":\"TARGET2-EUR\",\"version\":\"v2\"}";
        String sig = HmacSignatureVerifier.sign(secret, payload);

        assertTrue(HmacSignatureVerifier.verify(secret, payload, sig));
        assertFalse(HmacSignatureVerifier.verify(secret, payload + " ", sig));
        assertFalse(HmacSignatureVerifier.verify("wrong-secret", payload, sig));
        assertFalse(HmacSignatureVerifier.verify(secret, payload, ""));
        assertFalse(HmacSignatureVerifier.verify(secret, payload, null));
    }
}
