package io.sector7.blobfish.provisioning;

/**
 * BYOK (docs/adr/0001-byok-chaves-de-ia-por-tenant.md): o tenant nao
 * forneceu anthropic_api_key/openai_api_key. Falha antes de gastar um
 * container, nao depois.
 */
public class MissingTenantAiKeysException extends RuntimeException {

    public MissingTenantAiKeysException(String message) {
        super(message);
    }
}
