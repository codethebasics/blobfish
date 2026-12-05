package io.sector7.blobfish.provisioning;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * POST /v1/messages sintetico (INTEGRATION_GUIDE.md secao 3,
 * PROVISIONING_RUNBOOK.md passo 5) - prova que a instancia processa
 * uma mensagem de verdade (chama o provedor de IA etc.), nao so que o
 * processo subiu. "oi" sincrono, contact/message descartaveis.
 */
@Component
public class HttpBaileySmokeTester implements BaileySmokeTester {

    private final RestClient restClient;

    public HttpBaileySmokeTester(RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public void verify(String baseUrl, String apiKeyBailey, String botId) {
        try {
            SmokeTestResponse response = restClient.post()
                    .uri(baseUrl + "/v1/messages")
                    .header("Authorization", "Bearer " + apiKeyBailey)
                    .body(new SmokeTestRequest(botId,
                            new Contact("blobfish-smoke-test"),
                            new Message("smoke-" + UUID.randomUUID(), "text", "oi", Instant.now().toString())))
                    .retrieve()
                    .body(SmokeTestResponse.class);

            if (response == null || response.messages() == null || response.messages().isEmpty()) {
                throw new SmokeTestFailedException(
                        "Instancia em " + baseUrl + " respondeu o smoke test sem nenhuma mensagem");
            }
        } catch (RestClientException e) {
            throw new SmokeTestFailedException("Smoke test falhou pra instancia em " + baseUrl, e);
        }
    }

    private record SmokeTestRequest(@JsonProperty("bot_id") String botId, Contact contact, Message message) {
    }

    private record Contact(@JsonProperty("external_id") String externalId) {
    }

    private record Message(String id, String type, String text, String timestamp) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record SmokeTestResponse(List<Object> messages) {
    }
}
