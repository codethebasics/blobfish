package io.sector7.blobfish.service;

import io.sector7.blobfish.domain.Agent;
import io.sector7.blobfish.domain.AgentId;
import io.sector7.blobfish.domain.AgentNotProvisionedException;
import io.sector7.blobfish.domain.TenantId;
import io.sector7.blobfish.domain.WhatsAppChannelAlreadyConnectedException;
import io.sector7.blobfish.meta.MetaGraphClient;
import io.sector7.blobfish.provisioning.AgentConfigFileGenerator;
import io.sector7.blobfish.provisioning.BaileyProvisioner;
import io.sector7.blobfish.provisioning.BaileyProvisioningProperties;
import io.sector7.blobfish.provisioning.ProvisioningRequest;
import io.sector7.blobfish.repository.AgentRepository;
import org.springframework.security.crypto.keygen.KeyGenerators;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.util.Map;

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
    private final BaileyProvisioner baileyProvisioner;
    private final AgentConfigFileGenerator configFileGenerator;
    private final BaileyProvisioningProperties provisioningProperties;

    public WhatsAppChannelService(AgentService agentService, AgentRepository agentRepository, MetaGraphClient metaGraphClient,
                                   BaileyProvisioner baileyProvisioner, AgentConfigFileGenerator configFileGenerator,
                                   BaileyProvisioningProperties provisioningProperties) {
        this.agentService = agentService;
        this.agentRepository = agentRepository;
        this.metaGraphClient = metaGraphClient;
        this.baileyProvisioner = baileyProvisioner;
        this.configFileGenerator = configFileGenerator;
        this.provisioningProperties = provisioningProperties;
    }

    /**
     * Troca o `code` por um token de negócio, assina o app na WABA do
     * cliente, gera um `verifyToken` próprio (mesmo padrão de
     * `webhookSecret` - usado depois pra validar o desafio de
     * assinatura do webhook da Meta), reconfigura o container da
     * Bailey com as credenciais (mesma mecânica do Evolution,
     * `BaileyProvisioner#reconfigure`) e marca o canal como habilitado
     * - tudo num fluxo só, diferente do Evolution: o Embedded Signup
     * já conclui de forma síncrona, não precisa de polling pra esperar
     * um pareamento assíncrono. Nada é persistido se qualquer etapa
     * falhar - o tenant simplesmente repete o Embedded Signup (o
     * `code` consumido não é reutilizável de qualquer forma).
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

        reconfigureBaileyForWhatsApp(agent);
        agent.enableWhatsAppChannel();

        agentRepository.save(agent);
    }

    private void reconfigureBaileyForWhatsApp(Agent agent) {
        String agentIdValue = agent.id().value().toString();
        Path configFile = configFileGenerator.resolvePath(agentIdValue);

        Map<String, String> whatsAppEnvironment = Map.of(
                "WHATSAPP_ENABLED", "true",
                "WHATSAPP_PHONE_NUMBER_ID", agent.whatsAppPhoneNumberId(),
                "WHATSAPP_WABA_ID", agent.whatsAppWabaId(),
                "WHATSAPP_ACCESS_TOKEN", agent.whatsAppAccessToken(),
                "WHATSAPP_VERIFY_TOKEN", agent.whatsAppVerifyToken());

        ProvisioningRequest reconfigureRequest = new ProvisioningRequest(
                agentIdValue,
                provisioningProperties.defaultImageTag(),
                "ignorado-pelo-reconfigure",
                whatsAppEnvironment,
                Map.of(configFile.toAbsolutePath().toString(), AgentConfigFileGenerator.CONTAINER_MOUNT_PATH));

        baileyProvisioner.reconfigure(reconfigureRequest);
    }
}
