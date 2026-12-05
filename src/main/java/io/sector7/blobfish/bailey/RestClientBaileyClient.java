package io.sector7.blobfish.bailey;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;

@Component
public class RestClientBaileyClient implements BaileyClient {

    private final RestClient restClient;

    public RestClientBaileyClient(RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public WebhookSubscription subscribeWebhook(String baseUrl, String apiKeyBailey, String callbackUrl, String webhookSecret) {
        try {
            SubscriptionResponse response = restClient.post()
                    .uri(baseUrl + "/v1/webhooks/subscriptions")
                    .header("Authorization", "Bearer " + apiKeyBailey)
                    .body(new SubscriptionRequest(callbackUrl, webhookSecret,
                            List.of("reply.generated", "handoff.requested", "handoff.released",
                                    "conversation.closed", "kb.miss", "lead.qualified")))
                    .retrieve()
                    .body(SubscriptionResponse.class);

            if (response == null) {
                throw new BaileyIntegrationException("Resposta vazia da Bailey ao assinar webhook", null);
            }
            return new WebhookSubscription(response.id());
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode() == HttpStatus.UNAUTHORIZED || e.getStatusCode() == HttpStatus.FORBIDDEN) {
                throw new BaileyUnauthorizedException(
                        "api_key_bailey invalida ou sem o escopo events:manage");
            }
            throw new BaileyIntegrationException("Bailey recusou a assinatura do webhook", e);
        } catch (RestClientException e) {
            throw new BaileyIntegrationException("Falha ao comunicar com a Bailey em " + baseUrl, e);
        }
    }

    @Override
    public void unsubscribeWebhook(String baseUrl, String apiKeyBailey, String subscriptionId) {
        try {
            restClient.delete()
                    .uri(baseUrl + "/v1/webhooks/subscriptions/" + subscriptionId)
                    .header("Authorization", "Bearer " + apiKeyBailey)
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode() == HttpStatus.UNAUTHORIZED || e.getStatusCode() == HttpStatus.FORBIDDEN) {
                throw new BaileyUnauthorizedException(
                        "api_key_bailey invalida ou sem o escopo events:manage");
            }
            // 404 inclusa aqui de proposito - cobre tanto "assinatura ja
            // removida" quanto "a Bailey ainda nao tem esse endpoint"
            // (IMPLEMENTATION_CHECKLIST.md); quem chama decide se isso e
            // fatal ou nao.
            throw new BaileyIntegrationException("Bailey recusou o cancelamento do webhook", e);
        } catch (RestClientException e) {
            throw new BaileyIntegrationException("Falha ao comunicar com a Bailey em " + baseUrl, e);
        }
    }

    private record SubscriptionRequest(String url, String secret, @JsonProperty("event_types") List<String> eventTypes) {
    }

    private record SubscriptionResponse(String id) {
    }
}
