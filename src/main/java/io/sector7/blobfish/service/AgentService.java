package io.sector7.blobfish.service;

import io.sector7.blobfish.bailey.BaileyClient;
import io.sector7.blobfish.bailey.WebhookProperties;
import io.sector7.blobfish.domain.Agent;
import io.sector7.blobfish.domain.AgentId;
import io.sector7.blobfish.domain.AgentStatus;
import io.sector7.blobfish.domain.TenantId;
import io.sector7.blobfish.repository.AgentRepository;
import org.springframework.security.crypto.keygen.KeyGenerators;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.NoSuchElementException;

@Service
public class AgentService {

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

        baileyClient.subscribeWebhook(baseUrl, apiKeyBailey, callbackUrl, webhookSecret);

        Agent agent = new Agent(agentId, tenantId, name, baseUrl, apiKeyBailey, webhookSecret, AgentStatus.CONNECTED);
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
     * So remove o registro local - a Bailey ainda nao expoe um endpoint
     * de cancelamento de assinatura de webhook (INTEGRATION_GUIDE.md
     * secao 5 so documenta POST). A assinatura fica orfa do lado da
     * Bailey ate esse endpoint existir.
     */
    public void deleteForTenant(AgentId agentId, TenantId tenantId) {
        Agent agent = getForTenant(agentId, tenantId);
        agentRepository.delete(agent);
    }
}
