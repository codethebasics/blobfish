package io.sector7.blobfish.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import io.sector7.blobfish.bailey.InvalidWebhookSignatureException;
import io.sector7.blobfish.bailey.WebhookSignatureVerifier;
import io.sector7.blobfish.domain.Activity;
import io.sector7.blobfish.domain.Agent;
import io.sector7.blobfish.domain.AgentId;
import io.sector7.blobfish.repository.ActivityRepository;
import io.sector7.blobfish.repository.AgentRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.NoSuchElementException;

@Service
public class EventIngestionService {

    private final AgentRepository agentRepository;
    private final ActivityRepository activityRepository;
    private final WebhookSignatureVerifier signatureVerifier;
    private final ObjectMapper objectMapper;

    public EventIngestionService(AgentRepository agentRepository, ActivityRepository activityRepository,
                                  WebhookSignatureVerifier signatureVerifier, ObjectMapper objectMapper) {
        this.agentRepository = agentRepository;
        this.activityRepository = activityRepository;
        this.signatureVerifier = signatureVerifier;
        this.objectMapper = objectMapper;
    }

    /**
     * POST /v1/agents/{agentId}/events (ARCHITECTURE.md secao 5). So
     * confia no corpo depois de validar a assinatura HMAC com o
     * webhook_secret daquele agente - sem isso, a Bailey reagenda e
     * eventualmente marca a entrega como morta (DLQ) do lado dela.
     */
    public void ingest(AgentId agentId, String eventId, String timestamp, String signature, String rawBody) {
        Agent agent = agentRepository.findById(agentId.value())
                .orElseThrow(() -> new NoSuchElementException("Agente nao encontrado"));

        if (!signatureVerifier.isValid(timestamp, rawBody, agent.webhookSecret(), signature)) {
            throw new InvalidWebhookSignatureException("Assinatura invalida para o agente " + agentId.value());
        }

        if (activityRepository.existsByAgentIdAndEventId(agentId.value(), eventId)) {
            return;
        }

        JsonNode body = parse(rawBody);
        String type = body.path("type").asText();
        Instant occurredAt = Instant.parse(body.path("occurred_at").asText());

        activityRepository.save(new Activity(agentId, eventId, type, rawBody, occurredAt));
    }

    private JsonNode parse(String rawBody) {
        try {
            return objectMapper.readTree(rawBody);
        } catch (Exception e) {
            throw new IllegalArgumentException("Corpo do evento nao e um JSON valido", e);
        }
    }
}
