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
     * Recria **so** o container `app` com `appEnvironment` novo
     * mesclado ao que o container antigo ja tinha (M3 - ligar um
     * canal exige variaveis de ambiente novas, ADR 0011 da Bailey:
     * "mudar a configuracao de um agente ja criado... exige recriar o
     * container") - o `postgres` nao e tocado, continua rodando com
     * os mesmos dados. `request.dbPassword()` e ignorado aqui (so
     * usado por `provision()`) - o valor certo e recuperado do
     * ambiente do container antigo (`DB_PASSWORD`), nao precisa ser
     * lembrado por quem chama (ProvisioningCredentials deliberadamente
     * nao persiste isso). Pelo mesmo motivo, `request.appEnvironment()`
     * so precisa conter o que muda - o resto do env antigo (chaves de
     * IA, bootstrap API key etc.) e preservado automaticamente.
     * `request.volumeMounts()` NAO e mesclado - quem chama precisa
     * re-informar qualquer volume que ainda faca sentido. Mantem a
     * mesma porta do host que o `app` ja usava, pra `Agent.baseUrl`
     * nao precisar mudar.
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
