package com.commerceadda.payment.security;

import com.commerceadda.payment.config.PaymentProperties;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

@Component
public class HmacSignatureVerifier {

    private static final String HMAC_SHA256 = "HmacSHA256";
    private final byte[] secretBytes;

    public HmacSignatureVerifier(PaymentProperties properties) {
        if (properties.webhookSecret() == null || properties.webhookSecret().isBlank()) {
            throw new IllegalStateException("app.payment.webhook-secret must be configured");
        }
        this.secretBytes = properties.webhookSecret().getBytes(StandardCharsets.UTF_8);
    }

    public String signHex(String rawPayload) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secretBytes, HMAC_SHA256));
            byte[] digest = mac.doFinal(rawPayload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256 signature", ex);
        }
    }

    public boolean verify(String rawPayload, String providedHeader) {
        if (rawPayload == null || providedHeader == null || providedHeader.isBlank()) {
            return false;
        }
        String normalized = providedHeader.trim();
        if (normalized.regionMatches(true, 0, "sha256=", 0, 7)) {
            normalized = normalized.substring(7);
        }
        String expected = signHex(rawPayload);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                normalized.toLowerCase().getBytes(StandardCharsets.UTF_8)
        );
    }
}
