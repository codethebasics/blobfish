package io.sector7.blobfish.meta;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Config da aplicação Meta do próprio Blobfish (App ID/App Secret do
 * app registrado em developers.facebook.com com o produto WhatsApp,
 * usado pelo Embedded Signup - M3) - segredo de infraestrutura do
 * Blobfish, não por tenant/agente (cada agente ganha seu próprio
 * `phone_number_id`/`access_token` depois do Embedded Signup, ver
 * item futuro). Sem default pra appId/appSecret de propósito
 * (AGENTS.md regra 11, mesmo padrão de jwt-secret/evolution.*).
 * graphApiBaseUrl não é segredo, tem default com a versão estável da
 * Graph API no momento desta implementação.
 */
@ConfigurationProperties(prefix = "blobfish.meta")
public record MetaProperties(String appId, String appSecret, String graphApiBaseUrl) {
}
