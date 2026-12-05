package io.sector7.blobfish.service;

import io.sector7.blobfish.domain.AgentId;
import io.sector7.blobfish.domain.TenantId;
import io.sector7.blobfish.repository.ActivityRepository;
import io.sector7.blobfish.repository.AgentRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@Service
public class MetricsService {

    private final AgentRepository agentRepository;
    private final ActivityRepository activityRepository;

    public MetricsService(AgentRepository agentRepository, ActivityRepository activityRepository) {
        this.agentRepository = agentRepository;
        this.activityRepository = activityRepository;
    }

    public Map<String, Long> countsForAgent(AgentId agentId, TenantId tenantId, Instant from, Instant to) {
        agentRepository.findByIdAndTenantId(agentId.value(), tenantId.value())
                .orElseThrow(() -> new NoSuchElementException("Agente nao encontrado"));

        return toMap(activityRepository.countByAgentIdAndOccurredAtBetweenGroupedByType(agentId.value(), from, to));
    }

    public Map<String, Long> countsForTenant(TenantId tenantId, Instant from, Instant to) {
        List<java.util.UUID> agentIds = agentRepository.findAllByTenantId(tenantId.value()).stream()
                .map(agent -> agent.id().value())
                .toList();

        if (agentIds.isEmpty()) {
            return Map.of();
        }
        return toMap(activityRepository.countByAgentIdInAndOccurredAtBetweenGroupedByType(agentIds, from, to));
    }

    private Map<String, Long> toMap(List<ActivityRepository.ActivityTypeCount> rows) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (ActivityRepository.ActivityTypeCount row : rows) {
            counts.put(row.getType(), row.getTotal());
        }
        return counts;
    }
}
