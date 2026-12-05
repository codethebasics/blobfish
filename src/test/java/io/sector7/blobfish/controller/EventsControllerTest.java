package io.sector7.blobfish.controller;

import io.sector7.blobfish.domain.Agent;
import io.sector7.blobfish.domain.AgentId;
import io.sector7.blobfish.domain.AgentStatus;
import io.sector7.blobfish.domain.Tenant;
import io.sector7.blobfish.domain.TenantId;
import io.sector7.blobfish.repository.ActivityRepository;
import io.sector7.blobfish.repository.AgentRepository;
import io.sector7.blobfish.repository.TenantRepository;
import io.sector7.blobfish.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EventsControllerTest extends AbstractIntegrationTest {

    private static final String WEBHOOK_SECRET = "segredo-do-webhook-deste-agente";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private AgentRepository agentRepository;

    @Autowired
    private ActivityRepository activityRepository;

    private Agent seedAgent() {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        Agent agent = new Agent(AgentId.newId(), tenant.id(), "Recepcao",
                "https://bailey.clinicasorriso.com", "chave-bailey", WEBHOOK_SECRET, AgentStatus.CONNECTED);
        return agentRepository.save(agent);
    }

    private String sign(String timestamp, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(WEBHOOK_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] raw = mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8));
            return "sha256=" + HexFormat.of().formatHex(raw);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void eventoComAssinaturaValidaEhAceitoEGravado() throws Exception {
        Agent agent = seedAgent();
        String body = """
                {"id":"evt-1","type":"lead.qualified","occurred_at":"2026-12-03T12:00:00Z","bot_id":"clinica-sorriso","payload":{}}
                """.trim();
        String timestamp = "1780000000";

        mockMvc.perform(post("/v1/agents/" + agent.id().value() + "/events")
                        .header("X-Bailey-Event-Id", "evt-1")
                        .header("X-Bailey-Timestamp", timestamp)
                        .header("X-Bailey-Signature", sign(timestamp, body))
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isOk());

        assertThat(activityRepository.existsByAgentIdAndEventId(agent.id().value(), "evt-1")).isTrue();
    }

    @Test
    void assinaturaInvalidaDevolve401ENaoGravaNada() throws Exception {
        Agent agent = seedAgent();
        String body = """
                {"id":"evt-2","type":"lead.qualified","occurred_at":"2026-12-03T12:00:00Z","bot_id":"clinica-sorriso","payload":{}}
                """.trim();

        mockMvc.perform(post("/v1/agents/" + agent.id().value() + "/events")
                        .header("X-Bailey-Event-Id", "evt-2")
                        .header("X-Bailey-Timestamp", "1780000000")
                        .header("X-Bailey-Signature", "sha256=assinatura-forjada")
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isUnauthorized());

        assertThat(activityRepository.existsByAgentIdAndEventId(agent.id().value(), "evt-2")).isFalse();
    }

    @Test
    void eventoReentregueComMesmoIdNaoDuplicaActivity() throws Exception {
        Agent agent = seedAgent();
        String body = """
                {"id":"evt-3","type":"conversation.closed","occurred_at":"2026-12-03T12:00:00Z","bot_id":"clinica-sorriso","payload":{}}
                """.trim();
        String timestamp = "1780000000";
        String signature = sign(timestamp, body);

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/v1/agents/" + agent.id().value() + "/events")
                            .header("X-Bailey-Event-Id", "evt-3")
                            .header("X-Bailey-Timestamp", timestamp)
                            .header("X-Bailey-Signature", signature)
                            .contentType("application/json")
                            .content(body))
                    .andExpect(status().isOk());
        }

        assertThat(activityRepository.count()).isEqualTo(1);
    }

    @Test
    void agenteDesconhecidoDevolve404() throws Exception {
        String body = """
                {"id":"evt-4","type":"kb.miss","occurred_at":"2026-12-03T12:00:00Z","bot_id":"x","payload":{}}
                """.trim();

        mockMvc.perform(post("/v1/agents/" + UUID.randomUUID() + "/events")
                        .header("X-Bailey-Event-Id", "evt-4")
                        .header("X-Bailey-Timestamp", "1780000000")
                        .header("X-Bailey-Signature", "sha256=qualquer")
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isNotFound());
    }
}
