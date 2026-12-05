package io.sector7.blobfish.service;

import io.sector7.blobfish.domain.Agent;
import io.sector7.blobfish.domain.AgentId;
import io.sector7.blobfish.domain.AgentNotProvisionedException;
import io.sector7.blobfish.domain.TenantId;
import io.sector7.blobfish.domain.WhatsAppChannelAlreadyConnectedException;
import io.sector7.blobfish.meta.MetaGraphClient;
import io.sector7.blobfish.repository.AgentRepository;
import org.springframework.security.crypto.keygen.KeyGenerators;
import org.springframework.stereotype.Service;

/**
 * Embedded Signup da Meta (WhatsApp Cloud API, M3) - mesma nota de
 * escopo do EvolutionChannelService: só funciona de ponta a ponta pra
 * agentes provisionados pelo Blobfish.
 */
@Service
public class WhatsAppChannelService {

    private final AgentService agentService;
    private final AgentRepository agentRepository;
    private final MetaGraphClient metaGraphClient;

    public WhatsAppChannelService(AgentService agentService, AgentRepository agentRepository, MetaGraphClient metaGraphClient) {
        this.agentService = agentService;
        this.agentRepository = agentRepository;
        this.metaGraphClient = metaGraphClient;
    }

    /**
     * Troca o `code` por um token de negócio, assina o app na WABA do
     * cliente, gera um `verifyToken` próprio (mesmo padrão de
     * `webhookSecret` - usado depois pra validar o desafio de
     * assinatura do webhook da Meta) e guarda tudo no agente. Ainda
     * não "liga" o canal de verdade do lado da Bailey (item futuro,
     * reaproveita `BaileyProvisioner#reconfigure` como o Evolution).
     */
    public void connectChannel(AgentId agentId, TenantId tenantId, String code, String phoneNumberId, String wabaId) {
        Agent agent = agentService.getForTenant(agentId, tenantId);

        if (!agent.provisioned()) {
            throw new AgentNotProvisionedException(
                    "Conexao de canal via painel so esta disponivel pra agentes provisionados pelo Blobfish");
        }
        if (agent.whatsAppPhoneNumberId() != null) {
            throw new WhatsAppChannelAlreadyConnectedException(
                    "Esse agente ja tem um numero WhatsApp Cloud conectado: " + agent.whatsAppPhoneNumberId());
        }

        String accessToken = metaGraphClient.exchangeCodeForToken(code);
        metaGraphClient.subscribeApp(wabaId, accessToken);

        String verifyToken = KeyGenerators.string().generateKey();
        agent.connectWhatsAppCloudChannel(phoneNumberId, wabaId, accessToken, verifyToken);
        agentRepository.save(agent);
    }
}
