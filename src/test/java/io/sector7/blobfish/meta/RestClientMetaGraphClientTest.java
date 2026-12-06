package io.sector7.blobfish.meta;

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
 * Servidor HTTP embutido do JDK fazendo de conta da Graph API - mesmo
 * padrao de RestClientEvolutionClientTest/HttpBaileyHealthCheckerTest.
 * Endpoints/parametros/header conferidos contra a doc oficial da Meta
 * (ver nota de verificacao em MetaGraphClient) - prova que o client
 * monta a chamada certa, nao uma chamada real contra graph.facebook.com.
 */
class RestClientMetaGraphClientTest {

    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void trocaOCodeMandandoClientIdESecretEDevolveOToken() throws IOException {
        AtomicReference<String> receivedQuery = new AtomicReference<>();

        server = startServer("/oauth/access_token", exchange -> {
            receivedQuery.set(exchange.getRequestURI().getQuery());
            sendJson(exchange, 200, """
                    {"access_token": "token-de-negocio", "token_type": "bearer"}
                    """);
        });

        MetaGraphClient client = newClient();
        String token = client.exchangeCodeForToken("code-do-embedded-signup");

        assertThat(token).isEqualTo("token-de-negocio");
        assertThat(receivedQuery.get())
                .contains("client_id=app-id-de-teste", "client_secret=app-secret-de-teste", "code=code-do-embedded-signup");
    }

    @Test
    void assinaOAppNaWabaMandandoOTokenNoHeaderDeAutorizacao() throws IOException {
        AtomicReference<String> receivedAuthHeader = new AtomicReference<>();
        AtomicReference<String> receivedMethod = new AtomicReference<>();

        server = startServer("/waba-123/subscribed_apps", exchange -> {
            receivedAuthHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
            receivedMethod.set(exchange.getRequestMethod());
            sendJson(exchange, 200, """
                    {"success": true}
                    """);
        });

        MetaGraphClient client = newClient();
        client.subscribeApp("waba-123", "token-de-negocio");

        assertThat(receivedMethod.get()).isEqualTo("POST");
        assertThat(receivedAuthHeader.get()).isEqualTo("Bearer token-de-negocio");
    }

    @Test
    void falhaDeRedeLancaMetaIntegrationException() {
        MetaGraphClient client = new RestClientMetaGraphClient(RestClient.create(),
                new MetaProperties("app-id-de-teste", "app-secret-de-teste", "http://localhost:1"));

        assertThatThrownBy(() -> client.exchangeCodeForToken("qualquer-code"))
                .isInstanceOf(MetaIntegrationException.class);
    }

    private MetaGraphClient newClient() {
        return new RestClientMetaGraphClient(RestClient.create(),
                new MetaProperties("app-id-de-teste", "app-secret-de-teste", baseUrl(server)));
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
