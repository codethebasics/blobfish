package io.sector7.blobfish.provisioning;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Servidor HTTP embutido do JDK (com.sun.net.httpserver) em vez de um
 * container Docker real - BaileyHealthChecker so sabe fazer polling
 * HTTP, nao sabe nada sobre Docker; provar o fluxo completo contra a
 * imagem real da Bailey e responsabilidade do teste de ponta a ponta
 * (item futuro do M2), nao deste.
 */
class HttpBaileyHealthCheckerTest {

    private final HttpBaileyHealthChecker checker = new HttpBaileyHealthChecker();

    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void retornaSemErroQuandoActuatorHealthResponde200Imediatamente() throws IOException {
        server = startServerRespondingWith(200);

        assertThatCode(() -> checker.waitUntilHealthy(baseUrl(server), Duration.ofSeconds(5)))
                .doesNotThrowAnyException();
    }

    @Test
    void esperaVariasTentativasAteFicarSaudavel() throws IOException {
        AtomicInteger requestCount = new AtomicInteger();
        server = startServerRespondingWith(exchange -> {
            int status = requestCount.incrementAndGet() < 3 ? 503 : 200;
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });

        assertThatCode(() -> checker.waitUntilHealthy(baseUrl(server), Duration.ofSeconds(10)))
                .doesNotThrowAnyException();
        assertThat(requestCount.get()).isGreaterThanOrEqualTo(3);
    }

    @Test
    void lancaExcecaoSeNuncaFicaSaudavelDentroDoTimeout() throws IOException {
        server = startServerRespondingWith(503);

        assertThatThrownBy(() -> checker.waitUntilHealthy(baseUrl(server), Duration.ofSeconds(2)))
                .isInstanceOf(BaileyProvisioningException.class);
    }

    @Test
    void lancaExcecaoSeNadaEstaEscutandoNaquelaPorta() {
        assertThatThrownBy(() -> checker.waitUntilHealthy("http://localhost:1", Duration.ofSeconds(2)))
                .isInstanceOf(BaileyProvisioningException.class);
    }

    private static String baseUrl(HttpServer server) {
        return "http://localhost:" + server.getAddress().getPort();
    }

    private static HttpServer startServerRespondingWith(int status) throws IOException {
        return startServerRespondingWith(exchange -> {
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
    }

    private static HttpServer startServerRespondingWith(com.sun.net.httpserver.HttpHandler handler) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/actuator/health", handler);
        server.start();
        return server;
    }
}
