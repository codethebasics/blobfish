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
     * Recria **so** o container `app` com `appEnvironment`/`volumeMounts`
     * novos (M3 - ligar um canal exige variaveis de ambiente novas,
     * ADR 0011 da Bailey: "mudar a configuracao de um agente ja
     * criado... exige recriar o container") - o `postgres` nao e
     * tocado, continua rodando com os mesmos dados. Mantem a mesma
     * porta do host que o `app` ja usava, pra `Agent.baseUrl` nao
     * precisar mudar. `request.dbPassword()` precisa ser a MESMA
     * senha usada no `provision()` original - o postgres nao e
     * recriado, a senha dele nao muda; quem chama e responsavel por
     * lembrar esse valor (ainda nao persistido em lugar nenhum - ver
     * item futuro do M3 que efetivamente usa este metodo).
     *
     * @throws BaileyProvisioningException se a instancia nao tiver sido provisionada antes
     *                                      (nada para reconfigurar) ou qualquer etapa falhar.
     */
    ProvisionedBaileyInstance reconfigure(ProvisioningRequest request);

    /**
     * Remove os containers e a network de um agente - idempotente, nao
     * falha se nada existir (agente nunca provisionado, ou provisionado
     * manualmente, ou ja desprovisionado antes).
     */
    void deprovision(String agentId);
}
