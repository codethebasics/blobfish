package io.sector7.blobfish.domain;

/**
 * Operacao exige que o Blobfish controle o container do agente (M2) -
 * conexao de canal via painel so funciona de ponta a ponta pra
 * agentes provisionados, nao registrados manualmente
 * (IMPLEMENTATION_CHECKLIST.md M3, nota de escopo).
 */
public class AgentNotProvisionedException extends RuntimeException {

    public AgentNotProvisionedException(String message) {
        super(message);
    }
}
