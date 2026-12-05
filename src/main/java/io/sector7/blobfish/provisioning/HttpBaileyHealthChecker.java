package io.sector7.blobfish.provisioning;

import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;

/**
 * Mesmo contrato do healthcheck do docker-compose.yml da Bailey
 * (`curl -f http://localhost:8080/actuator/health`), checado do host
 * (via a porta ja mapeada por BaileyProvisioner) em vez de de dentro
 * do container - mesmo endpoint, mesmo criterio de "saudavel" (200),
 * sem depender de `docker exec`/`curl` existirem na imagem.
 */
@Component
public class HttpBaileyHealthChecker implements BaileyHealthChecker {

    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(60);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration POLL_INTERVAL = Duration.ofSeconds(1);

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Override
    public void waitUntilHealthy(String baseUrl) {
        waitUntilHealthy(baseUrl, DEFAULT_TIMEOUT);
    }

    @Override
    public void waitUntilHealthy(String baseUrl, Duration timeout) {
        Instant deadline = Instant.now().plus(timeout);
        while (Instant.now().isBefore(deadline)) {
            if (isHealthy(baseUrl)) {
                return;
            }
            sleep(POLL_INTERVAL);
        }
        throw new BaileyProvisioningException(
                "Instancia em " + baseUrl + " nao respondeu /actuator/health saudavel em " + timeout.getSeconds() + "s");
    }

    private boolean isHealthy(String baseUrl) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/actuator/health"))
                    .timeout(REQUEST_TIMEOUT)
                    .GET()
                    .build();
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            return response.statusCode() == 200;
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BaileyProvisioningException("Interrompido esperando " + baseUrl + "/actuator/health", e);
        }
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BaileyProvisioningException("Interrompido esperando o healthcheck", e);
        }
    }
}
