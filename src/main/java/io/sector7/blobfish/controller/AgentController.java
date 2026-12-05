package io.sector7.blobfish.controller;

import io.sector7.blobfish.controller.dto.AgentResponse;
import io.sector7.blobfish.controller.dto.CreateAgentRequest;
import io.sector7.blobfish.domain.AgentId;
import io.sector7.blobfish.security.CurrentPrincipal;
import io.sector7.blobfish.service.AgentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/v1/agents")
public class AgentController {

    private final AgentService agentService;

    public AgentController(AgentService agentService) {
        this.agentService = agentService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AgentResponse create(@Valid @RequestBody CreateAgentRequest request) {
        var tenantId = CurrentPrincipal.get().tenantId();
        var agent = request.isManualRegistration()
                ? agentService.create(tenantId, request.name(), request.baseUrl(), request.apiKeyBailey())
                : agentService.createProvisioned(tenantId, request.name(), request.anthropicApiKey(), request.openAiApiKey());
        return AgentResponse.from(agent);
    }

    @GetMapping
    public List<AgentResponse> list() {
        return agentService.listForTenant(CurrentPrincipal.get().tenantId()).stream()
                .map(AgentResponse::from)
                .toList();
    }

    @GetMapping("/{id}")
    public AgentResponse get(@PathVariable String id) {
        var agent = agentService.getForTenant(AgentId.of(id), CurrentPrincipal.get().tenantId());
        return AgentResponse.from(agent);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        agentService.deleteForTenant(AgentId.of(id), CurrentPrincipal.get().tenantId());
    }
}
