package io.sector7.blobfish.service;

import io.sector7.blobfish.domain.Agent;
import io.sector7.blobfish.domain.AgentId;
import io.sector7.blobfish.domain.AgentNotProvisionedException;
import io.sector7.blobfish.domain.TenantId;
import io.sector7.blobfish.evolution.EvolutionChannelAlreadyConnectedException;
import io.sector7.blobfish.evolution.EvolutionClient;
import io.sector7.blobfish.evolution.EvolutionInstance;
import io.sector7.blobfish.repository.AgentRepository;
import org.springframework.stereotype.Service;

/**
 * Pareamento do canal Evolution (M3) - so funciona de ponta a ponta
 * pra agentes provisionados pelo Blobfish (nota de escopo do
 * checklist): entregar a credencial pra Bailey exige recriar o
 * container dela (BaileyProvisioner#reconfigure, item futuro), que
 * so existe pra agentes que o Blobfish controla o container de.
 */
@Service
public class EvolutionChannelService {

    private final AgentService agentService;
    private final AgentRepository agentRepository;
    private final EvolutionClient evolutionClient;

    public EvolutionChannelService(AgentService agentService, AgentRepository agentRepository, EvolutionClient evolutionClient) {
        this.agentService = agentService;
        this.agentRepository = agentRepository;
        this.evolutionClient = evolutionClient;
    }

    /**
     * Cria a instance na Evolution e guarda a credencial no agente -
     * o canal ainda nao esta "ligado" de verdade (isso so acontece
     * quando o pareamento conclui e o container e reconfigurado,
     * item futuro). Devolve so o que o painel precisa pra mostrar o
     * QR, nunca a api key da instance.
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
}
