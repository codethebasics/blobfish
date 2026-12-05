package io.sector7.blobfish.domain;

import io.sector7.blobfish.security.ApiKeyBaileyConverter;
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

    @Convert(converter = ApiKeyBaileyConverter.class)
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

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Agent() {
    }

    public Agent(AgentId id, TenantId tenantId, String name, String baseUrl,
                 String apiKeyBailey, String webhookSecret, AgentStatus status) {
        this(id, tenantId, name, baseUrl, apiKeyBailey, webhookSecret, status, null);
    }

    public Agent(AgentId id, TenantId tenantId, String name, String baseUrl, String apiKeyBailey,
                 String webhookSecret, AgentStatus status, String baileyWebhookSubscriptionId) {
        this.id = id.value();
        this.tenantId = tenantId.value();
        this.name = name;
        this.baseUrl = baseUrl;
        this.apiKeyBailey = apiKeyBailey;
        this.webhookSecret = webhookSecret;
        this.status = status;
        this.baileyWebhookSubscriptionId = baileyWebhookSubscriptionId;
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

    /**
     * Smoke test pos-provisionamento falhou (IMPLEMENTATION_CHECKLIST.md,
     * M2) - a instancia existe e a assinatura de webhook ja foi feita,
     * so o processamento de ponta a ponta nao funcionou. Marca o
     * registro em vez de desfaze-lo, pro tenant conseguir ver/corrigir.
     */
    public void markFailed() {
        this.status = AgentStatus.FAILED;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
