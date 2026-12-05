package io.sector7.blobfish.controller;

import io.sector7.blobfish.domain.AgentId;
import io.sector7.blobfish.service.EventIngestionService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Recebe eventos assinados de UMA Bailey (maquina-a-maquina, HMAC por
 * agente - nao usa o JWT do painel). Rota publica em SecurityConfig.
 */
@RestController
@RequestMapping("/v1/agents/{agentId}/events")
public class EventsController {

    private final EventIngestionService eventIngestionService;

    public EventsController(EventIngestionService eventIngestionService) {
        this.eventIngestionService = eventIngestionService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.OK)
    public void receive(
            @PathVariable String agentId,
            @RequestHeader("X-Bailey-Event-Id") String eventId,
            @RequestHeader("X-Bailey-Timestamp") String timestamp,
            @RequestHeader("X-Bailey-Signature") String signature,
            @RequestBody String rawBody) {
        eventIngestionService.ingest(AgentId.of(agentId), eventId, timestamp, signature, rawBody);
    }
}
