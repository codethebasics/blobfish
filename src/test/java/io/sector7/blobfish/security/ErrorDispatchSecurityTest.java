package io.sector7.blobfish.security;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * webEnvironment = RANDOM_PORT de proposito, diferente do resto da suite
 * (AbstractIntegrationTest usa MOCK) - o bug coberto aqui so existe num
 * container servlet de verdade: o forward interno do Spring Boot pra
 * `/error` (BasicErrorController) e uma requisicao nova que passa de novo
 * pelo filtro de seguranca, e MockMvc nunca executa esse forward (achado
 * ao testar a stack local containerizada via curl - os 85 testes com
 * MockMvc nunca pegaram isso). Sem `/error` no permitAll do
 * SecurityConfig, qualquer erro (400 de validacao, 500 de excecao nao
 * mapeada) era mascarado como 401 antes do corpo/status real chegar no
 * cliente - no frontend isso disparava o logout automatico de sessao
 * expirada pra erros que nao tinham nada a ver com autenticacao.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
        "blobfish.security.jwt-secret=teste-apenas-nao-usar-em-producao-0123456789abcdef",
        "blobfish.security.jwt-ttl=PT8H",
        "blobfish.security.encryption-key=outro-segredo-de-teste-nao-usar-em-producao",
        "blobfish.webhook.callback-base-url=http://localhost:8090"
})
class ErrorDispatchSecurityTest {

    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @LocalServerPort
    private int port;

    @Test
    void erroDeValidacaoNoServidorRealDevolve400NaoMascaradoPor401() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/v1/auth/register"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"tenant_name":"Clinica Nova","email":"erro-validacao@clinica.com","password":"curta"}
                        """))
                .build();

        HttpResponse<String> response = HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(400);
    }
}
