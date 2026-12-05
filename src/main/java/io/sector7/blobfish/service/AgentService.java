package io.sector7.blobfish.service;

import io.sector7.blobfish.bailey.BaileyClient;
import io.sector7.blobfish.bailey.BaileyIntegrationException;
import io.sector7.blobfish.bailey.WebhookProperties;
import io.sector7.blobfish.bailey.WebhookSubscription;
import io.sector7.blobfish.domain.Agent;
import io.sector7.blobfish.domain.AgentId;
import io.sector7.blobfish.domain.AgentStatus;
import io.sector7.blobfish.domain.TenantId;
import io.sector7.blobfish.repository.AgentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.keygen.KeyGenerators;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.NoSuchElementException;

@Service
public class AgentService {

    private static final Logger log = LoggerFactory.getLogger(AgentService.class);

    private final AgentRepository agentRepository;
    private final BaileyClient baileyClient;
    private final WebhookProperties webhookProperties;

    public AgentService(AgentRepository agentRepository, BaileyClient baileyClient, WebhookProperties webhookProperties) {
        this.agentRepository = agentRepository;
        this.baileyClient = baileyClient;
        this.webhookProperties = webhookProperties;
    }

    public Agent create(TenantId tenantId, String name, String baseUrl, String apiKeyBailey) {
        AgentId agentId = AgentId.newId();
        String webhookSecret = KeyGenerators.string().generateKey();
        String callbackUrl = webhookProperties.callbackBaseUrl() + "/v1/agents/" + agentId.value() + "/events";

        WebhookSubscription subscription = baileyClient.subscribeWebhook(baseUrl, apiKeyBailey, callbackUrl, webhookSecret);

        Agent agent = new Agent(agentId, tenantId, name, baseUrl, apiKeyBailey, webhookSecret,
                AgentStatus.CONNECTED, subscription.id());
        return agentRepository.save(agent);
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

        agentRepository.delete(agent);
    }
}
