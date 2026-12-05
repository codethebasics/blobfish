package io.sector7.blobfish.bailey;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** URL publica do proprio Blobfish, usada como callback_url ao assinar webhooks na Bailey. */
@ConfigurationProperties(prefix = "blobfish.webhook")
public record WebhookProperties(String callbackBaseUrl) {
}
