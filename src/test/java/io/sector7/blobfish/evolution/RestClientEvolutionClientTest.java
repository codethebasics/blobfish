package io.sector7.blobfish.evolution;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Servidor HTTP embutido do JDK fazendo de conta de Evolution - mesmo
 * padrao de HttpBaileyHealthCheckerTest: sem Evolution de verdade,
 * prova que o client manda a requisicao certa (header apikey, corpo,
 * path) e entende a resposta real documentada
 * (https://docs.evolutionfoundation.com.br, verificado antes de
 * implementar - instance/hash/qrcode como siblings no corpo).
 */
class RestClientEvolutionClientTest {

    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void criaInstanceEDevolveHashEQrCode() throws IOException {
        AtomicReference<String> receivedApiKeyHeader = new AtomicReference<>();
        AtomicReference<String> receivedBody = new AtomicReference<>();

        server = startServer("/instance/create", exchange -> {
            receivedApiKeyHeader.set(exchange.getRequestHeaders().getFirst("apikey"));
            receivedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));

            String responseBody = """
                    {
                      "instance": {"instanceName": "agente-1", "instanceId": "inst-123", "integration": "WHATSAPP-BAILEYS", "status": "created"},
                      "hash": "hash-da-instance",
                      "qrcode": {"pairingCode": null, "code": "2@abc", "base64": "data:image/png;base64,abc123", "count": 1}
                    }
                    """;
            sendJson(exchange, 201, responseBody);
        });

        EvolutionClient client = newClient();
        EvolutionInstance instance = client.createInstance("agente-1");

        assertThat(instance.instanceName()).isEqualTo("agente-1");
        assertThat(instance.instanceId()).isEqualTo("inst-123");
        assertThat(instance.apiKey()).isEqualTo("hash-da-instance");
        assertThat(instance.qrCodeBase64()).isEqualTo("data:image/png;base64,abc123");

        assertThat(receivedApiKeyHeader.get()).isEqualTo("chave-global-de-teste");
        assertThat(receivedBody.get()).contains("\"instanceName\":\"agente-1\"", "\"qrcode\":true");
    }

    @Test
    void checaConnectionStateEConverteParaOEnum() throws IOException {
        server = startServer("/instance/connectionState/agente-1", exchange -> sendJson(exchange, 200, """
                {"instance": {"instanceName": "agente-1", "state": "open"}}
                """));

        EvolutionClient client = newClient();

        assertThat(client.connectionState("agente-1")).isEqualTo(EvolutionConnectionState.OPEN);
    }

    @Test
    void removeAInstanceMandandoApikeyNoHeader() throws IOException {
        AtomicReference<String> receivedApiKeyHeader = new AtomicReference<>();
        AtomicReference<String> receivedMethod = new AtomicReference<>();

        server = startServer("/instance/delete/agente-1", exchange -> {
            receivedApiKeyHeader.set(exchange.getRequestHeaders().getFirst("apikey"));
            receivedMethod.set(exchange.getRequestMethod());
            sendJson(exchange, 200, """
                    {"success": true, "message": "Instance deleted successfully"}
                    """);
        });

        EvolutionClient client = newClient();
        client.deleteInstance("agente-1");

        assertThat(receivedMethod.get()).isEqualTo("DELETE");
        assertThat(receivedApiKeyHeader.get()).isEqualTo("chave-global-de-teste");
    }

    @Test
    void falhaDeRedeLancaEvolutionIntegrationException() {
        EvolutionClient client = new RestClientEvolutionClient(RestClient.create(),
                new EvolutionProperties("http://localhost:1", "qualquer"));

        assertThatThrownBy(() -> client.createInstance("agente-1"))
                .isInstanceOf(EvolutionIntegrationException.class);
    }

    private EvolutionClient newClient() {
        return new RestClientEvolutionClient(RestClient.create(),
                new EvolutionProperties(baseUrl(server), "chave-global-de-teste"));
    }

    private static String baseUrl(HttpServer server) {
        return "http://localhost:" + server.getAddress().getPort();
    }

    private static HttpServer startServer(String path, com.sun.net.httpserver.HttpHandler handler) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext(path, handler);
        server.start();
        return server;
    }

    private static void sendJson(com.sun.net.httpserver.HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
