package io.sector7.blobfish.evolution;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class RestClientEvolutionClient implements EvolutionClient {

    private static final String INTEGRATION = "WHATSAPP-BAILEYS";

    private final RestClient restClient;
    private final EvolutionProperties properties;

    public RestClientEvolutionClient(RestClient restClient, EvolutionProperties properties) {
        this.restClient = restClient;
        this.properties = properties;
    }

    @Override
    public EvolutionInstance createInstance(String instanceName) {
        try {
            CreateInstanceResponse response = restClient.post()
                    .uri(properties.baseUrl() + "/instance/create")
                    .header("apikey", properties.globalApiKey())
                    .body(new CreateInstanceRequest(instanceName, INTEGRATION, true))
                    .retrieve()
                    .body(CreateInstanceResponse.class);

            if (response == null || response.instance() == null || response.instance().instanceName() == null) {
                throw new EvolutionIntegrationException(
                        "Resposta vazia/invalida da Evolution ao criar a instance " + instanceName, null);
            }

            String qrCodeBase64 = response.qrcode() != null ? response.qrcode().base64() : null;
            return new EvolutionInstance(response.instance().instanceName(), response.instance().instanceId(),
                    response.hash(), qrCodeBase64);
        } catch (RestClientException e) {
            throw new EvolutionIntegrationException("Falha ao criar a instance " + instanceName + " na Evolution", e);
        }
    }

    @Override
    public EvolutionConnectionState connectionState(String instanceName) {
        try {
            ConnectionStateResponse response = restClient.get()
                    .uri(properties.baseUrl() + "/instance/connectionState/" + instanceName)
                    .header("apikey", properties.globalApiKey())
                    .retrieve()
                    .body(ConnectionStateResponse.class);

            if (response == null || response.instance() == null || response.instance().state() == null) {
                throw new EvolutionIntegrationException(
                        "Resposta vazia/invalida da Evolution ao checar status da instance " + instanceName, null);
            }
            return EvolutionConnectionState.valueOf(response.instance().state().toUpperCase());
        } catch (RestClientException e) {
            throw new EvolutionIntegrationException("Falha ao checar status da instance " + instanceName + " na Evolution", e);
        }
    }

    @Override
    public void deleteInstance(String instanceName) {
        try {
            restClient.delete()
                    .uri(properties.baseUrl() + "/instance/delete/" + instanceName)
                    .header("apikey", properties.globalApiKey())
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            throw new EvolutionIntegrationException("Falha ao remover a instance " + instanceName + " na Evolution", e);
        }
    }

    private record CreateInstanceRequest(@JsonProperty("instanceName") String instanceName, String integration, boolean qrcode) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record CreateInstanceResponse(CreatedInstanceInfo instance, String hash, QrCode qrcode) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record CreatedInstanceInfo(@JsonProperty("instanceName") String instanceName, @JsonProperty("instanceId") String instanceId) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record QrCode(String base64) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ConnectionStateResponse(ConnectionStateInstanceInfo instance) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ConnectionStateInstanceInfo(@JsonProperty("instanceName") String instanceName, String state) {
    }
}
