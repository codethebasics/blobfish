package io.sector7.blobfish.controller;

import io.sector7.blobfish.controller.dto.WhatsAppEmbeddedSignupRequest;
import io.sector7.blobfish.domain.AgentId;
import io.sector7.blobfish.security.CurrentPrincipal;
import io.sector7.blobfish.service.WhatsAppChannelService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/agents/{agentId}/channels/whatsapp-cloud")
public class WhatsAppChannelController {

    private final WhatsAppChannelService whatsAppChannelService;

    public WhatsAppChannelController(WhatsAppChannelService whatsAppChannelService) {
        this.whatsAppChannelService = whatsAppChannelService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public void connectChannel(@PathVariable String agentId, @Valid @RequestBody WhatsAppEmbeddedSignupRequest request) {
        whatsAppChannelService.connectChannel(AgentId.of(agentId), CurrentPrincipal.get().tenantId(),
                request.code(), request.phoneNumberId(), request.wabaId());
    }
}
