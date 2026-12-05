package io.sector7.blobfish.service;

import io.sector7.blobfish.bailey.BaileyClient;
import io.sector7.blobfish.bailey.BaileyIntegrationException;
import io.sector7.blobfish.bailey.WebhookProperties;
import io.sector7.blobfish.bailey.WebhookSubscription;
import io.sector7.blobfish.domain.Agent;
import io.sector7.blobfish.domain.AgentId;
import io.sector7.blobfish.domain.AgentStatus;
import io.sector7.blobfish.domain.TenantId;
import io.sector7.blobfish.evolution.EvolutionClient;
import io.sector7.blobfish.evolution.EvolutionIntegrationException;
import io.sector7.blobfish.provisioning.AgentConfigFileGenerator;
import io.sector7.blobfish.provisioning.BaileyHealthChecker;
import io.sector7.blobfish.provisioning.BaileyProvisioner;
import io.sector7.blobfish.provisioning.BaileyProvisioningProperties;
import io.sector7.blobfish.provisioning.BaileySmokeTester;
import io.sector7.blobfish.provisioning.ProvisionedBaileyInstance;
import io.sector7.blobfish.provisioning.ProvisioningCredentials;
import io.sector7.blobfish.provisioning.ProvisioningCredentialsGenerator;
import io.sector7.blobfish.provisioning.ProvisioningRequest;
import io.sector7.blobfish.provisioning.SmokeTestFailedException;
import io.sector7.blobfish.repository.AgentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.keygen.KeyGenerators;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@Service
public class AgentService {

    private static final Logger log = LoggerFactory.getLogger(AgentService.class);

    private final AgentRepository agentRepository;
    private final BaileyClient baileyClient;
    private final WebhookProperties webhookProperties;
    private final BaileyProvisioner baileyProvisioner;
    private final BaileyHealthChecker healthChecker;
    private final ProvisioningCredentialsGenerator credentialsGenerator;
    private final AgentConfigFileGenerator configFileGenerator;
    private final BaileyProvisioningProperties provisioningProperties;
    private final BaileySmokeTester smokeTester;
    private final EvolutionClient evolutionClient;

    public AgentService(AgentRepository agentRepository, BaileyClient baileyClient, WebhookProperties webhookProperties,
                         BaileyProvisioner baileyProvisioner, BaileyHealthChecker healthChecker,
                         ProvisioningCredentialsGenerator credentialsGenerator, AgentConfigFileGenerator configFileGenerator,
                         BaileyProvisioningProperties provisioningProperties, BaileySmokeTester smokeTester,
                         EvolutionClient evolutionClient) {
        this.agentRepository = agentRepository;
        this.baileyClient = baileyClient;
        this.webhookProperties = webhookProperties;
        this.baileyProvisioner = baileyProvisioner;
        this.healthChecker = healthChecker;
        this.credentialsGenerator = credentialsGenerator;
        this.configFileGenerator = configFileGenerator;
        this.provisioningProperties = provisioningProperties;
        this.smokeTester = smokeTester;
        this.evolutionClient = evolutionClient;
    }

    /** Registro manual de uma Bailey já provisionada em outro lugar (M1). */
    public Agent create(TenantId tenantId, String name, String baseUrl, String apiKeyBailey) {
        return subscribeAndSave(AgentId.newId(), tenantId, name, baseUrl, apiKeyBailey, false);
    }

    /**
     * Provisiona uma instância Bailey nova (container postgres + app,
     * ARCHITECTURE.md M2) e a registra como agente - reaproveita o
     * mesmo fluxo de assinatura de webhook do registro manual acima,
     * só que com a instância recém-criada em vez de uma já existente.
     * Rollback (deprovision) se qualquer etapa falhar antes da
     * assinatura do webhook ter sido confirmada.
     *
     * O smoke test final (IMPLEMENTATION_CHECKLIST.md) é tratado
     * diferente das etapas anteriores de propósito: nesse ponto a
     * instância já existe, responde, e já está assinada - só a
     * chamada de ponta a ponta falhou (tipicamente chave de IA
     * inválida/sem crédito, algo que o health check não valida). O
     * agente fica salvo como FAILED em vez de ser desprovisionado -
     * o tenant precisa conseguir ver/corrigir, não só receber um erro
     * e não ter nada pra mostrar.
     */
    public Agent createProvisioned(TenantId tenantId, String name, String anthropicApiKey, String openAiApiKey) {
        AgentId agentId = AgentId.newId();
        String agentIdValue = agentId.value().toString();

        ProvisioningCredentials credentials = credentialsGenerator.generate(anthropicApiKey, openAiApiKey);
        Path configFile = configFileGenerator.write(agentIdValue, agentIdValue, name, null);

        Map<String, String> appEnvironment = new HashMap<>(credentials.appEnvironment());
        appEnvironment.put("SPRING_CONFIG_ADDITIONAL_LOCATION", "file:" + AgentConfigFileGenerator.CONTAINER_MOUNT_PATH);

        ProvisioningRequest provisioningRequest = new ProvisioningRequest(
                agentIdValue,
                provisioningProperties.defaultImageTag(),
                credentials.dbPassword(),
                appEnvironment,
                Map.of(configFile.toAbsolutePath().toString(), AgentConfigFileGenerator.CONTAINER_MOUNT_PATH));

        Agent agent;
        try {
            ProvisionedBaileyInstance instance = baileyProvisioner.provision(provisioningRequest);
            healthChecker.waitUntilHealthy(instance.baseUrl());
            agent = subscribeAndSave(agentId, tenantId, name, instance.baseUrl(), credentials.bootstrapApiKey(), true);
        } catch (RuntimeException e) {
            log.warn("Criacao do agente provisionado {} falhou, desprovisionando a instancia", agentIdValue, e);
            baileyProvisioner.deprovision(agentIdValue);
            throw e;
        }

        try {
            smokeTester.verify(agent.baseUrl(), credentials.bootstrapApiKey(), agentIdValue);
        } catch (SmokeTestFailedException e) {
            log.warn("Smoke test falhou pro agente provisionado {} - marcando como FAILED", agentIdValue, e);
            agent.markFailed();
            agent = agentRepository.save(agent);
        }

        return agent;
    }

    public List<Agent> listForTenant(TenantId tenantId) {
        return agentRepository.findAllByTenantId(tenantId.value());
    }

    public Agent getForTenant(AgentId agentId, TenantId tenantId) {
        return agentRepository.findByIdAndTenantId(agentId.value(), tenantId.value())
                .orElseThrow(() -> new NoSuchElementException("Agente nao encontrado"));
    }

    /**
     * Tenta cancelar a assinatura do webhook na Bailey antes de remover
     * o registro local (IMPLEMENTATION_CHECKLIST.md) - best-effort: se
     * a Bailey nao tiver o endpoint ainda (404, hoje sempre o caso), ou
     * estiver fora do ar, loga um aviso mas remove o registro local
     * assim mesmo. O tenant e quem decide se quer desconectar um
     * agente, nao devia ficar preso a disponibilidade da Bailey dele.
     *
     * Se o agente foi provisionado pelo Blobfish (nao so registrado),
     * tambem derruba o container (PROVISIONING_RUNBOOK.md,
     * "Decomissionar uma instancia") - best-effort, mesmo motivo
     * acima. O postgres provisionado nao usa volume nomeado
     * (DockerCliBaileyProvisioner), entao remover o container ja
     * descarta os dados junto - nao ha um passo separado de "volume".
     *
     * Se o agente tiver um canal Evolution conectado
     * (evolutionInstanceName != null), tambem remove a instance na
     * Evolution (IMPLEMENTATION_CHECKLIST.md M3) - best-effort, mesmo
     * motivo acima: nao deixar o tenant preso a disponibilidade de um
     * servico de terceiro so pra apagar o proprio registro.
     *
     * LGPD: o runbook tambem sugere exportar/apagar contatos por
     * `externalId` antes de descartar, quando aplicavel - nao
     * automatizado aqui porque a Bailey nao expoe um jeito de listar
     * todos os contatos de uma instancia (so export/delete por id
     * conhecido), entao o Blobfish nao tem como descobrir quais
     * existem pra fazer isso sozinho. Decisao de reter ou nao os
     * dados antes de decomissionar continua manual, do lado de quem
     * opera (mesma ressalva do runbook).
     */
    public void deleteForTenant(AgentId agentId, TenantId tenantId) {
        Agent agent = getForTenant(agentId, tenantId);

        if (agent.baileyWebhookSubscriptionId() != null) {
            try {
                baileyClient.unsubscribeWebhook(agent.baseUrl(), agent.apiKeyBailey(), agent.baileyWebhookSubscriptionId());
            } catch (BaileyIntegrationException e) {
                log.warn("Nao foi possivel cancelar a assinatura do webhook na Bailey para o agente {} - "
                        + "removendo o registro local assim mesmo", agentId.value(), e);
            }
        }

        if (agent.provisioned()) {
            baileyProvisioner.deprovision(agentId.value().toString());
        }

        if (agent.evolutionInstanceName() != null) {
            try {
                evolutionClient.deleteInstance(agent.evolutionInstanceName());
            } catch (EvolutionIntegrationException e) {
                log.warn("Nao foi possivel remover a instance Evolution {} ao deletar o agente {} - "
                        + "removendo o registro local assim mesmo", agent.evolutionInstanceName(), agentId.value(), e);
            }
        }

        agentRepository.delete(agent);
    }

    private Agent subscribeAndSave(AgentId agentId, TenantId tenantId, String name, String baseUrl,
                                    String apiKeyBailey, boolean provisioned) {
        String webhookSecret = KeyGenerators.string().generateKey();
        String callbackUrl = webhookProperties.callbackBaseUrl() + "/v1/agents/" + agentId.value() + "/events";

        WebhookSubscription subscription = baileyClient.subscribeWebhook(baseUrl, apiKeyBailey, callbackUrl, webhookSecret);

        Agent agent = new Agent(agentId, tenantId, name, baseUrl, apiKeyBailey, webhookSecret,
                AgentStatus.CONNECTED, subscription.id(), provisioned);
        return agentRepository.save(agent);
    }
}
