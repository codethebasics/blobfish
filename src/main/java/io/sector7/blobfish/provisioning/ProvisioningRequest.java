package io.sector7.blobfish.provisioning;

import java.util.Map;
import java.util.Objects;

/**
 * agentId identifica os containers/network ("blobfish-agent-<id>...") -
 * precisa ser unico e seguir as regras de nome do Docker
 * ([a-zA-Z0-9][a-zA-Z0-9_.-]+). imageTag seleciona a versao da imagem
 * publicada (ex. "develop"); dbPassword e interno, so pra postgres/app
 * conversarem - quem gera o valor e responsabilidade de quem chama
 * (item "Geracao de credenciais da instancia" do M2). appEnvironment
 * sao variaveis de ambiente extras do container app (chaves de IA,
 * bootstrap API key etc.) - este provisionador nao sabe o que ha
 * dentro, so repassa.
 */
public record ProvisioningRequest(String agentId, String imageTag, String dbPassword, Map<String, String> appEnvironment) {

    public ProvisioningRequest {
        Objects.requireNonNull(agentId, "agentId");
        Objects.requireNonNull(imageTag, "imageTag");
        Objects.requireNonNull(dbPassword, "dbPassword");
        appEnvironment = Map.copyOf(Objects.requireNonNullElse(appEnvironment, Map.of()));
    }
}
