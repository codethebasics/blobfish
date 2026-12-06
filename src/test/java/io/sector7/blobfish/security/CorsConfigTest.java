package io.sector7.blobfish.security;

import io.sector7.blobfish.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Prova que uma origem de frontend configurada via
 * blobfish.cors.allowed-origins recebe os headers de CORS certos, e
 * que uma origem nao configurada nao recebe nenhum - sem isso, o
 * preflight do browser bloqueia qualquer chamada antes dela chegar
 * no backend (IMPLEMENTATION_CHECKLIST.md, pre-requisito do frontend).
 */
@TestPropertySource(properties = "blobfish.cors.allowed-origins=http://localhost:5173")
class CorsConfigTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void preflightDeOrigemPermitidaDevolveOsHeadersDeCors() throws Exception {
        mockMvc.perform(options("/v1/agents")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "Authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }

    @Test
    void preflightDeOrigemNaoPermitidaNaoDevolveHeaderDeCors() throws Exception {
        mockMvc.perform(options("/v1/agents")
                        .header("Origin", "http://attacker.example")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void chamadaRealDeOrigemPermitidaSemTokenAindaDevolve401MasComHeaderDeCors() throws Exception {
        // CORS controla se o browser consegue LER a resposta, nao se o
        // backend exige autenticacao - as duas coisas sao independentes.
        mockMvc.perform(get("/v1/agents").header("Origin", "http://localhost:5173"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }
}
