package io.sector7.blobfish.domain;

import io.sector7.blobfish.security.EncryptedStringConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "agents")
public class Agent {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private String name;

    @Column(name = "base_url", nullable = false)
    private String baseUrl;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "api_key_bailey", nullable = false)
    private String apiKeyBailey;

    @Column(name = "webhook_secret", nullable = false)
    private String webhookSecret;

    /**
     * Id devolvido pela Bailey ao assinar o webhook (ARCHITECTURE.md
     * secao 4) - guardado pra poder pedir o cancelamento dela ao
     * remover o agente. Nullable: so existe depois que a Bailey tiver
     * um endpoint de cancelamento (IMPLEMENTATION_CHECKLIST.md).
     */
    @Column(name = "bailey_webhook_subscription_id")
    private String baileyWebhookSubscriptionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AgentStatus status;

    /**
     * Distingue um agente provisionado pelo Blobfish (container
     * próprio, M2 - DELETE também derruba o container) de um
     * registrado manualmente apontando pra uma Bailey já existente
     * (M1 - DELETE só esquece o registro).
     */
    @Column(nullable = false)
    private boolean provisioned;

    /**
     * Canal Evolution (WhatsApp self-hosted, M3) - nulos enquanto o
     * agente nao tiver esse canal pareado. instanceName nao e segredo
     * (so um identificador); apiKey e a chave especifica da instance
     * devolvida pela Evolution na criacao (ARCHITECTURE.md M3, ADR
     * 0002), cifrada em repouso como qualquer credencial de agente.
     */
    @Column(name = "evolution_instance_name")
    private String evolutionInstanceName;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "evolution_api_key")
    private String evolutionApiKey;

    /**
     * Verdadeiro so depois que o pareamento concluiu
     * (EvolutionConnectionState.OPEN) e o container da Bailey foi
     * reconfigurado com as credenciais da instance
     * (BaileyProvisioner#reconfigure) - antes disso a instance pode
     * existir (evolutionInstanceName != null) mas a Bailey ainda nao
     * sabe falar com ela.
     */
    @Column(name = "evolution_channel_enabled", nullable = false)
    private boolean evolutionChannelEnabled;

    /**
     * Canal WhatsApp Cloud API (Embedded Signup da Meta, M3) - nulos
     * enquanto o agente nao tiver esse canal conectado. phoneNumberId/
     * wabaId nao sao segredo (so identificadores devolvidos pelo SDK
     * JS do Embedded Signup, ver MetaGraphClient); accessToken e
     * verifyToken sao cifrados em repouso como qualquer credencial de
     * agente (verifyToken e gerado pelo Blobfish, usado pra validar o
     * desafio de assinatura do webhook da Meta).
     */
    @Column(name = "whatsapp_phone_number_id")
    private String whatsAppPhoneNumberId;

    @Column(name = "whatsapp_waba_id")
    private String whatsAppWabaId;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "whatsapp_access_token")
    private String whatsAppAccessToken;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "whatsapp_verify_token")
    private String whatsAppVerifyToken;

    /**
     * Verdadeiro depois que o container da Bailey foi reconfigurado
     * com as credenciais do WhatsApp Cloud
     * (BaileyProvisioner#reconfigure) - diferente do Evolution, o
     * Embedded Signup já conclui de forma síncrona (sem pareamento
     * assíncrono pra esperar), então isso é ligado no mesmo fluxo que
     * guarda as credenciais (WhatsAppChannelService#connectChannel).
     */
    @Column(name = "whatsapp_channel_enabled", nullable = false)
    private boolean whatsAppChannelEnabled;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Agent() {
    }

    public Agent(AgentId id, TenantId tenantId, String name, String baseUrl,
                 String apiKeyBailey, String webhookSecret, AgentStatus status) {
        this(id, tenantId, name, baseUrl, apiKeyBailey, webhookSecret, status, null, false);
    }

    public Agent(AgentId id, TenantId tenantId, String name, String baseUrl, String apiKeyBailey,
                 String webhookSecret, AgentStatus status, String baileyWebhookSubscriptionId) {
        this(id, tenantId, name, baseUrl, apiKeyBailey, webhookSecret, status, baileyWebhookSubscriptionId, false);
    }

    public Agent(AgentId id, TenantId tenantId, String name, String baseUrl, String apiKeyBailey,
                 String webhookSecret, AgentStatus status, String baileyWebhookSubscriptionId, boolean provisioned) {
        this.id = id.value();
        this.tenantId = tenantId.value();
        this.name = name;
        this.baseUrl = baseUrl;
        this.apiKeyBailey = apiKeyBailey;
        this.webhookSecret = webhookSecret;
        this.status = status;
        this.baileyWebhookSubscriptionId = baileyWebhookSubscriptionId;
        this.provisioned = provisioned;
        this.createdAt = Instant.now();
    }

    public AgentId id() {
        return new AgentId(id);
    }

    public TenantId tenantId() {
        return new TenantId(tenantId);
    }

    public String name() {
        return name;
    }

    public String baseUrl() {
        return baseUrl;
    }

    public String apiKeyBailey() {
        return apiKeyBailey;
    }

    public String webhookSecret() {
        return webhookSecret;
    }

    public String baileyWebhookSubscriptionId() {
        return baileyWebhookSubscriptionId;
    }

    public AgentStatus status() {
        return status;
    }

    public boolean provisioned() {
        return provisioned;
    }

    /**
     * Smoke test pos-provisionamento falhou (IMPLEMENTATION_CHECKLIST.md,
     * M2) - a instancia existe e a assinatura de webhook ja foi feita,
     * so o processamento de ponta a ponta nao funcionou. Marca o
     * registro em vez de desfaze-lo, pro tenant conseguir ver/corrigir.
     */
    public void markFailed() {
        this.status = AgentStatus.FAILED;
    }

    public String evolutionInstanceName() {
        return evolutionInstanceName;
    }

    public String evolutionApiKey() {
        return evolutionApiKey;
    }

    /** Instance Evolution criada pra este agente (ainda nao necessariamente pareada - ver EvolutionConnectionState). */
    public void connectEvolutionChannel(String instanceName, String apiKey) {
        this.evolutionInstanceName = instanceName;
        this.evolutionApiKey = apiKey;
    }

    public boolean evolutionChannelEnabled() {
        return evolutionChannelEnabled;
    }

    /** Pareamento concluiu e a Bailey ja foi reconfigurada pra falar com a instance Evolution. */
    public void enableEvolutionChannel() {
        this.evolutionChannelEnabled = true;
    }

    /**
     * Desconecta o canal (EvolutionChannelService#disconnectChannel) -
     * volta ao estado "nunca pareado", permitindo iniciar um
     * pareamento novo depois. Nao desfaz a reconfiguracao da Bailey
     * (o container continua com o env antigo) - um pareamento novo
     * sobrescreve essas variaveis de novo quando concluir.
     */
    public void disconnectEvolutionChannel() {
        this.evolutionInstanceName = null;
        this.evolutionApiKey = null;
        this.evolutionChannelEnabled = false;
    }

    public String whatsAppPhoneNumberId() {
        return whatsAppPhoneNumberId;
    }

    public String whatsAppWabaId() {
        return whatsAppWabaId;
    }

    public String whatsAppAccessToken() {
        return whatsAppAccessToken;
    }

    public String whatsAppVerifyToken() {
        return whatsAppVerifyToken;
    }

    /** Credenciais do canal WhatsApp Cloud obtidas apos o Embedded Signup (MetaGraphClient). */
    public void connectWhatsAppCloudChannel(String phoneNumberId, String wabaId, String accessToken, String verifyToken) {
        this.whatsAppPhoneNumberId = phoneNumberId;
        this.whatsAppWabaId = wabaId;
        this.whatsAppAccessToken = accessToken;
        this.whatsAppVerifyToken = verifyToken;
    }

    public boolean whatsAppChannelEnabled() {
        return whatsAppChannelEnabled;
    }

    /** Bailey ja foi reconfigurada e sabe falar com o numero WhatsApp Cloud conectado. */
    public void enableWhatsAppChannel() {
        this.whatsAppChannelEnabled = true;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
