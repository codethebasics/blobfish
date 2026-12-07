package io.sector7.blobfish.controller.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.sector7.blobfish.domain.Agent;

import java.time.Instant;

public record AgentResponse(
        String id,
        String name,
        @JsonProperty("base_url") String baseUrl,
        String status,
        boolean provisioned,
        @JsonProperty("whatsapp_channel_enabled") boolean whatsAppChannelEnabled,
        @JsonProperty("created_at") Instant createdAt) {

    public static AgentResponse from(Agent agent) {
        return new AgentResponse(
                agent.id().value().toString(),
                agent.name(),
                agent.baseUrl(),
                agent.status().name(),
                agent.provisioned(),
                agent.whatsAppChannelEnabled(),
                agent.createdAt());
    }
}
