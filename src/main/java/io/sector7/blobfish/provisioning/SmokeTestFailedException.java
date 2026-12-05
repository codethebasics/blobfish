package io.sector7.blobfish.provisioning;

/**
 * Falha do smoke test pos-provisionamento (POST /v1/messages sintetico,
 * PROVISIONING_RUNBOOK.md passo 5) - diferente de uma falha de
 * provisionamento/health-check: a instancia existe, responde, e a
 * assinatura de webhook ja foi feita - so a chamada de ponta a ponta
 * (tipicamente chave de IA invalida/sem credito, algo que o
 * /actuator/health nao valida) falhou. Quem trata isso marca o agente
 * como FAILED em vez de desprovisionar.
 */
public class SmokeTestFailedException extends RuntimeException {

    public SmokeTestFailedException(String message) {
        super(message);
    }

    public SmokeTestFailedException(String message, Throwable cause) {
        super(message, cause);
    }
}
