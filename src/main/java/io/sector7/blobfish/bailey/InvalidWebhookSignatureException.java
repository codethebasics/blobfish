package io.sector7.blobfish.bailey;

/** Assinatura HMAC do webhook nao confere com o webhook_secret do agente. */
public class InvalidWebhookSignatureException extends RuntimeException {

    public InvalidWebhookSignatureException(String message) {
        super(message);
    }
}
