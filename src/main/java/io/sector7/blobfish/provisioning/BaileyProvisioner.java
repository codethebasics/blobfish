package io.sector7.blobfish.provisioning;

/**
 * Sobe/derruba uma instancia Bailey isolada (postgres + app) via Docker
 * (ARCHITECTURE.md M2, ADR 0011 da Bailey - "o painel e responsavel por
 * provisionar banco, subir o container"). So orquestra containers; nao
 * sabe nada sobre tenant/billing/credenciais de IA - isso e
 * responsabilidade de quem chama (ver outros itens do M2).
 */
public interface BaileyProvisioner {

    /**
     * @throws BaileyProvisioningException se qualquer etapa falhar - nesse caso
     *                                      os recursos ja criados (network, containers) sao
     *                                      removidos antes de propagar o erro.
     */
    ProvisionedBaileyInstance provision(ProvisioningRequest request);

    /**
     * Remove os containers e a network de um agente - idempotente, nao
     * falha se nada existir (agente nunca provisionado, ou provisionado
     * manualmente, ou ja desprovisionado antes).
     */
    void deprovision(String agentId);
}
