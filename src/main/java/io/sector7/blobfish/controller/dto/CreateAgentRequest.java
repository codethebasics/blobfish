package io.sector7.blobfish.controller.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;

public record CreateAgentRequest(
        @NotBlank String name,
        @JsonProperty("base_url") @NotBlank String baseUrl,
        @JsonProperty("api_key_bailey") @NotBlank String apiKeyBailey) {
}
