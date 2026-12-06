package io.sector7.blobfish.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Origens do frontend autorizadas a chamar esta API via browser
 * (`blobfish-frontend`, AGENTS.md - SPA separada, outra origem).
 * Sem default de proposito, mesmo padrao de jwt-secret/evolution.* -
 * por seguranca, nenhuma origem e permitida ate ser configurada
 * explicitamente (sem isso, o preflight do browser bloqueia tudo
 * antes de qualquer chamada chegar no backend).
 */
@ConfigurationProperties(prefix = "blobfish.cors")
public record CorsProperties(List<String> allowedOrigins) {

    public CorsProperties {
        allowedOrigins = allowedOrigins == null
                ? List.of()
                : allowedOrigins.stream().map(String::trim).filter(origin -> !origin.isBlank()).toList();
    }
}
