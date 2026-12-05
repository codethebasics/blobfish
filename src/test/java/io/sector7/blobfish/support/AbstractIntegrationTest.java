package io.sector7.blobfish.support;

import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "blobfish.security.jwt-secret=teste-apenas-nao-usar-em-producao-0123456789abcdef",
        "blobfish.security.jwt-ttl=PT8H",
        "blobfish.security.encryption-key=outro-segredo-de-teste-nao-usar-em-producao",
        "blobfish.webhook.callback-base-url=http://localhost:8090"
})
@Transactional
public abstract class AbstractIntegrationTest {

    /*
     * Padrao "singleton container" do Testcontainers: SEM @Testcontainers/
     * @Container aqui - essas anotacoes param o container no afterAll da
     * classe de teste "dona", mesmo sendo um campo static compartilhado,
     * deixando a porta velha morta pra proxima classe de teste. Start
     * manual, sem stop - o Ryuk mata o container quando a JVM termina.
     */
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
}
