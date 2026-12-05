package io.sector7.blobfish.controller;

import io.sector7.blobfish.controller.dto.MetricsResponse;
import io.sector7.blobfish.domain.AgentId;
import io.sector7.blobfish.security.CurrentPrincipal;
import io.sector7.blobfish.service.MetricsService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
public class MetricsController {

    private final MetricsService metricsService;

    public MetricsController(MetricsService metricsService) {
        this.metricsService = metricsService;
    }

    @GetMapping("/v1/agents/{agentId}/metrics")
    public MetricsResponse agentMetrics(
            @PathVariable String agentId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        var counts = metricsService.countsForAgent(AgentId.of(agentId), CurrentPrincipal.get().tenantId(), from, to);
        return new MetricsResponse(from, to, counts);
    }

    @GetMapping("/v1/tenants/me/metrics")
    public MetricsResponse tenantMetrics(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        var counts = metricsService.countsForTenant(CurrentPrincipal.get().tenantId(), from, to);
        return new MetricsResponse(from, to, counts);
    }
}
