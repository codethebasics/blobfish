package io.sector7.blobfish.service;

import io.sector7.blobfish.domain.Agent;
import io.sector7.blobfish.domain.AgentId;
import io.sector7.blobfish.domain.AgentNotProvisionedException;
import io.sector7.blobfish.domain.TenantId;
import io.sector7.blobfish.evolution.EvolutionChannelAlreadyConnectedException;
import io.sector7.blobfish.evolution.EvolutionChannelStatus;
import io.sector7.blobfish.evolution.EvolutionClient;
import io.sector7.blobfish.evolution.EvolutionConnectionState;
import io.sector7.blobfish.evolution.EvolutionInstance;
import io.sector7.blobfish.evolution.EvolutionIntegrationException;
import io.sector7.blobfish.evolution.EvolutionPairingNotStartedException;
import io.sector7.blobfish.evolution.EvolutionProperties;
import io.sector7.blobfish.provisioning.AgentConfigFileGenerator;
import io.sector7.blobfish.provisioning.BaileyProvisioner;
import io.sector7.blobfish.provisioning.BaileyProvisioningProperties;
import io.sector7.blobfish.provisioning.ProvisioningRequest;
import io.sector7.blobfish.repository.AgentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.util.Map;

/**
 * Pareamento do canal Evolution (M3) - so funciona de ponta a ponta
 * pra agentes provisionados pelo Blobfish (nota de escopo do
 * checklist): entregar a credencial pra Bailey exige recriar o
 * container dela (BaileyProvisioner#reconfigure).
 */
@Service
public class EvolutionChannelService {

    private static final Logger log = LoggerFactory.getLogger(EvolutionChannelService.class);

    private final AgentService agentService;
    private final AgentRepository agentRepository;
    private final EvolutionClient evolutionClient;
    private final BaileyProvisioner baileyProvisioner;
    private final AgentConfigFileGenerator configFileGenerator;
    private final BaileyProvisioningProperties provisioningProperties;
    private final EvolutionProperties evolutionProperties;

    public EvolutionChannelService(AgentService agentService, AgentRepository agentRepository, EvolutionClient evolutionClient,
                                    BaileyProvisioner baileyProvisioner, AgentConfigFileGenerator configFileGenerator,
                                    BaileyProvisioningProperties provisioningProperties, EvolutionProperties evolutionProperties) {
        this.agentService = agentService;
        this.agentRepository = agentRepository;
        this.evolutionClient = evolutionClient;
        this.baileyProvisioner = baileyProvisioner;
        this.configFileGenerator = configFileGenerator;
        this.provisioningProperties = provisioningProperties;
        this.evolutionProperties = evolutionProperties;
    }

    /**
     * Cria a instance na Evolution e guarda a credencial no agente -
     * o canal ainda nao esta "ligado" de verdade (isso so acontece
     * quando o pareamento conclui e o container e reconfigurado, ver
     * checkPairingStatus). Devolve so o que o painel precisa pra
     * mostrar o QR, nunca a api key da instance.
     */
    public EvolutionInstance startPairing(AgentId agentId, TenantId tenantId) {
        Agent agent = agentService.getForTenant(agentId, tenantId);

        if (!agent.provisioned()) {
            throw new AgentNotProvisionedException(
                    "Conexao de canal via painel so esta disponivel pra agentes provisionados pelo Blobfish");
        }
        if (agent.evolutionInstanceName() != null) {
            throw new EvolutionChannelAlreadyConnectedException(
                    "Esse agente ja tem uma instance Evolution criada: " + agent.evolutionInstanceName());
        }

        EvolutionInstance instance = evolutionClient.createInstance(agentId.value().toString());

        agent.connectEvolutionChannel(instance.instanceName(), instance.apiKey());
        agentRepository.save(agent);

        return instance;
    }

    /**
     * Polling do pareamento (painel chama ate dar OPEN). Na primeira
     * vez que ve OPEN, reconfigura o container da Bailey com as
     * credenciais da instance (BaileyProvisioner#reconfigure) e marca
     * o canal como habilitado - chamadas seguintes com o canal ja
     * habilitado so consultam o estado, nao recriam o container de
     * novo.
     */
    public EvolutionChannelStatus checkPairingStatus(AgentId agentId, TenantId tenantId) {
        Agent agent = agentService.getForTenant(agentId, tenantId);

        if (agent.evolutionInstanceName() == null) {
            throw new EvolutionPairingNotStartedException(
                    "Esse agente ainda nao tem pareamento Evolution iniciado - chame o POST primeiro");
        }

        EvolutionConnectionState state = evolutionClient.connectionState(agent.evolutionInstanceName());

        if (state == EvolutionConnectionState.OPEN && !agent.evolutionChannelEnabled()) {
            reconfigureBaileyForEvolution(agent);
            agent.enableEvolutionChannel();
            agentRepository.save(agent);
        }

        return new EvolutionChannelStatus(state, agent.evolutionChannelEnabled());
    }

    /**
     * Desconecta o canal: remove a instance na Evolution (best-effort,
     * mesmo espirito de AgentService#deleteForTenant pro webhook/
     * container da Bailey - falha ao remover na Evolution nao impede
     * de desconectar o registro local) e volta o agente ao estado
     * "nunca pareado", permitindo iniciar um pareamento novo depois.
     * Nao desfaz a reconfiguracao da Bailey (ver javadoc de
     * Agent#disconnectEvolutionChannel) - fora de escopo deste item.
     */
    public void disconnectChannel(AgentId agentId, TenantId tenantId) {
        Agent agent = agentService.getForTenant(agentId, tenantId);

        if (agent.evolutionInstanceName() == null) {
            throw new EvolutionPairingNotStartedException(
                    "Esse agente nao tem um canal Evolution conectado pra desconectar");
        }

        try {
            evolutionClient.deleteInstance(agent.evolutionInstanceName());
        } catch (EvolutionIntegrationException e) {
            log.warn("Nao foi possivel remover a instance Evolution {} ao desconectar o canal do agente {} - "
                    + "desconectando o registro local assim mesmo", agent.evolutionInstanceName(), agentId.value(), e);
        }

        agent.disconnectEvolutionChannel();
        agentRepository.save(agent);
    }

    private void reconfigureBaileyForEvolution(Agent agent) {
        String agentIdValue = agent.id().value().toString();
        Path configFile = configFileGenerator.resolvePath(agentIdValue);

        Map<String, String> evolutionEnvironment = Map.of(
                "EVOLUTION_ENABLED", "true",
                "EVOLUTION_BASE_URL", evolutionProperties.baseUrl(),
                "EVOLUTION_INSTANCE_NAME", agent.evolutionInstanceName(),
                "EVOLUTION_API_KEY", agent.evolutionApiKey());

        ProvisioningRequest reconfigureRequest = new ProvisioningRequest(
                agentIdValue,
                provisioningProperties.defaultImageTag(),
                "ignorado-pelo-reconfigure",
                evolutionEnvironment,
                Map.of(configFile.toAbsolutePath().toString(), AgentConfigFileGenerator.CONTAINER_MOUNT_PATH));

        baileyProvisioner.reconfigure(reconfigureRequest);
    }
}
