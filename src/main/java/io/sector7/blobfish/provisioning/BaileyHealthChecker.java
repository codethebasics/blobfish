package io.sector7.blobfish.provisioning;

import java.time.Duration;

/**
 * Espera uma instancia Bailey provisionada ficar saudavel. Interface
 * separada da implementacao real (ao lado de BaileyClient/BaileyProvisioner)
 * pra poder ser trocada por um fake nos testes de orquestracao
 * (AgentService) sem precisar de um servidor HTTP de verdade.
 */
public interface BaileyHealthChecker {

    void waitUntilHealthy(String baseUrl);

    /**
     * @throws BaileyProvisioningException se nao ficar saudavel dentro do timeout.
     */
    void waitUntilHealthy(String baseUrl, Duration timeout);
}
