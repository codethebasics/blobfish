package io.sector7.blobfish.provisioning;

/**
 * Prova que uma instancia recem-provisionada funciona de ponta a
 * ponta - nao so que o processo subiu (isso e BaileyHealthChecker).
 * Interface separada (ao lado de BaileyClient/BaileyProvisioner/
 * BaileyHealthChecker) pra ter fake nos testes de orquestracao.
 */
public interface BaileySmokeTester {

    /** @throws SmokeTestFailedException se a instancia nao responder uma mensagem de verdade. */
    void verify(String baseUrl, String apiKeyBailey, String botId);
}
