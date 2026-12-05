package io.sector7.blobfish.bailey;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Mesmo esquema de assinatura que a Bailey usa pra entregar webhooks
 * (INTEGRATION_GUIDE.md secao 5, WebhookDeliveryJob#attemptDelivery):
 * sha256=HMAC-SHA256(timestamp + "." + corpo, segredo).
 */
@Component
public class WebhookSignatureVerifier {

    public boolean isValid(String timestamp, String rawBody, String webhookSecret, String signatureHeader) {
        String expected = "sha256=" + HexFormat.of().formatHex(
                hmacSha256((timestamp + "." + rawBody).getBytes(StandardCharsets.UTF_8), webhookSecret));
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signatureHeader.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] hmacSha256(byte[] body, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal(body);
        } catch (Exception e) {
            throw new IllegalStateException("Falha ao calcular HMAC-SHA256", e);
        }
    }
}
