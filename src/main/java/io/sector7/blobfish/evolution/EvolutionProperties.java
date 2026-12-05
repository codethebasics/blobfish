package io.sector7.blobfish.evolution;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Config do servidor Evolution compartilhado (ADR 0002) - segredo de
 * infraestrutura do proprio Blobfish, nao por tenant/agente. Sem
 * default de proposito (AGENTS.md regra 11, mesmo padrao de
 * jwt-secret/encryption-key).
 */
@ConfigurationProperties(prefix = "blobfish.evolution")
public record EvolutionProperties(String baseUrl, String globalApiKey) {
}
