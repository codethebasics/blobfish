package io.sector7.blobfish.meta;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class RestClientMetaGraphClient implements MetaGraphClient {

    private final RestClient restClient;
    private final MetaProperties properties;

    public RestClientMetaGraphClient(RestClient restClient, MetaProperties properties) {
        this.restClient = restClient;
        this.properties = properties;
    }

    @Override
    public String exchangeCodeForToken(String code) {
        try {
            AccessTokenResponse response = restClient.get()
                    .uri(properties.graphApiBaseUrl() + "/oauth/access_token?client_id={clientId}&client_secret={clientSecret}&code={code}",
                            properties.appId(), properties.appSecret(), code)
                    .retrieve()
                    .body(AccessTokenResponse.class);

            if (response == null || response.accessToken() == null) {
                throw new MetaIntegrationException("Resposta vazia/invalida da Meta ao trocar o code por um token", null);
            }
            return response.accessToken();
        } catch (RestClientException e) {
            throw new MetaIntegrationException("Falha ao trocar o code por um token na Meta", e);
        }
    }

    @Override
    public void subscribeApp(String wabaId, String accessToken) {
        try {
            restClient.post()
                    .uri(properties.graphApiBaseUrl() + "/" + wabaId + "/subscribed_apps")
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            throw new MetaIntegrationException("Falha ao assinar o app na WABA " + wabaId + " na Meta", e);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record AccessTokenResponse(@JsonProperty("access_token") String accessToken) {
    }
}
