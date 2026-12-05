package com.commerceadda.payment.security;

import com.commerceadda.payment.config.PaymentProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HmacSignatureVerifierTest {

    private final HmacSignatureVerifier verifier = new HmacSignatureVerifier(
            new PaymentProperties("commerceadda_dev_webhook_secret_key_32bytes", 30, 30000, 10)
    );

    @Test
    void verifiesExactHexAndSha256PrefixedSignaturesAndRejectsTampering() {
        String payload = "{\"providerEventId\":\"evt_1\",\"eventType\":\"payment.succeeded\"}";
        String sig = verifier.signHex(payload);

        assertThat(verifier.verify(payload, sig)).isTrue();
        assertThat(verifier.verify(payload, "sha256=" + sig)).isTrue();
        assertThat(verifier.verify(payload + " ", sig)).isFalse();
        assertThat(verifier.verify(payload, "deadbeef")).isFalse();
        assertThat(verifier.verify(payload, null)).isFalse();
    }
}
