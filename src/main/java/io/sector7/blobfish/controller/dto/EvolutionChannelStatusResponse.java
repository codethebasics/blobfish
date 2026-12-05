package io.sector7.blobfish.controller.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.sector7.blobfish.evolution.EvolutionChannelStatus;

public record EvolutionChannelStatusResponse(
        @JsonProperty("connection_state") String connectionState,
        @JsonProperty("channel_enabled") boolean channelEnabled) {

    public static EvolutionChannelStatusResponse from(EvolutionChannelStatus status) {
        return new EvolutionChannelStatusResponse(status.connectionState().name(), status.channelEnabled());
    }
}
