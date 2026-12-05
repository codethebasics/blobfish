package io.sector7.blobfish.controller.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;

/**
 * Dois modos no mesmo endpoint (IMPLEMENTATION_CHECKLIST.md, M2):
 * registro manual de uma Bailey já provisionada (base_url +
 * api_key_bailey) ou provisionamento automatizado (anthropic_api_key +
 * openai_api_key, BYOK - docs/adr/0001-...md). Nenhum dos dois pares
 * é @NotBlank aqui porque cada um só é obrigatório no modo
 * correspondente - a validação de qual par é exigido fica no
 * AgentService, não em bean validation (não dá pra expressar "ou um
 * par ou o outro" com anotações simples sem um validador próprio).
 */
public record CreateAgentRequest(
        @NotBlank String name,
        @JsonProperty("base_url") String baseUrl,
        @JsonProperty("api_key_bailey") String apiKeyBailey,
        @JsonProperty("anthropic_api_key") String anthropicApiKey,
        @JsonProperty("openai_api_key") String openAiApiKey) {

    public boolean isManualRegistration() {
        return baseUrl != null && !baseUrl.isBlank();
    }
}
