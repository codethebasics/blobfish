package io.sector7.blobfish.controller;

import io.sector7.blobfish.controller.dto.EvolutionChannelStatusResponse;
import io.sector7.blobfish.controller.dto.EvolutionPairingResponse;
import io.sector7.blobfish.domain.AgentId;
import io.sector7.blobfish.security.CurrentPrincipal;
import io.sector7.blobfish.service.EvolutionChannelService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/agents/{agentId}/channels/evolution")
public class EvolutionChannelController {

    private final EvolutionChannelService evolutionChannelService;

    public EvolutionChannelController(EvolutionChannelService evolutionChannelService) {
        this.evolutionChannelService = evolutionChannelService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EvolutionPairingResponse startPairing(@PathVariable String agentId) {
        var instance = evolutionChannelService.startPairing(AgentId.of(agentId), CurrentPrincipal.get().tenantId());
        return EvolutionPairingResponse.from(instance);
    }

    @GetMapping
    public EvolutionChannelStatusResponse pairingStatus(@PathVariable String agentId) {
        var status = evolutionChannelService.checkPairingStatus(AgentId.of(agentId), CurrentPrincipal.get().tenantId());
        return EvolutionChannelStatusResponse.from(status);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disconnectChannel(@PathVariable String agentId) {
        evolutionChannelService.disconnectChannel(AgentId.of(agentId), CurrentPrincipal.get().tenantId());
    }
}
