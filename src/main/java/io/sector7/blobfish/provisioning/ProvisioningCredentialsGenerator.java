package io.sector7.blobfish.provisioning;

import org.springframework.security.crypto.keygen.KeyGenerators;
import org.springframework.stereotype.Component;

import java.util.HexFormat;
import java.util.Map;

/**
 * Gera as credenciais de uma instancia nova (ARCHITECTURE.md M2):
 * BAILEY_SECURITY_BOOTSTRAP_API_KEY forte (a Bailey cria a primeira
 * API key sozinha no boot com ela - M6 dela) e DB_PASSWORD, e repassa
 * as chaves de IA do tenant (BYOK, docs/adr/0001-...md) sem guarda-las
 * em nenhum outro lugar alem do necessario pra passar como env var.
 */
@Component
public class ProvisioningCredentialsGenerator {

    public ProvisioningCredentials generate(String tenantAnthropicApiKey, String tenantOpenAiApiKey) {
        if (isBlank(tenantAnthropicApiKey) || isBlank(tenantOpenAiApiKey)) {
            throw new MissingTenantAiKeysException(
                    "anthropic_api_key e openai_api_key sao obrigatorias pra provisionar um agente (BYOK)");
        }

        String bootstrapApiKey = HexFormat.of().formatHex(KeyGenerators.secureRandom(32).generateKey());
        String dbPassword = KeyGenerators.string().generateKey();

        Map<String, String> appEnvironment = Map.of(
                "BAILEY_SECURITY_BOOTSTRAP_API_KEY", bootstrapApiKey,
                "ANTHROPIC_API_KEY", tenantAnthropicApiKey,
                "OPENAI_API_KEY", tenantOpenAiApiKey);

        return new ProvisioningCredentials(bootstrapApiKey, dbPassword, appEnvironment);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
