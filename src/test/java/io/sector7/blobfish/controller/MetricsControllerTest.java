package io.sector7.blobfish.controller;

import io.sector7.blobfish.domain.Activity;
import io.sector7.blobfish.domain.Agent;
import io.sector7.blobfish.domain.AgentId;
import io.sector7.blobfish.domain.AgentStatus;
import io.sector7.blobfish.domain.Role;
import io.sector7.blobfish.domain.Tenant;
import io.sector7.blobfish.domain.TenantId;
import io.sector7.blobfish.domain.User;
import io.sector7.blobfish.domain.UserId;
import io.sector7.blobfish.repository.ActivityRepository;
import io.sector7.blobfish.repository.AgentRepository;
import io.sector7.blobfish.repository.TenantRepository;
import io.sector7.blobfish.repository.UserRepository;
import io.sector7.blobfish.security.JwtService;
import io.sector7.blobfish.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MetricsControllerTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AgentRepository agentRepository;

    @Autowired
    private ActivityRepository activityRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private String tokenFor(Tenant tenant) {
        User user = new User(UserId.newId(), tenant.id(),
                "operador-" + tenant.id().value() + "@teste.com",
                passwordEncoder.encode("qualquer"), Role.OPERATOR);
        userRepository.save(user);
        return jwtService.issue(user.id(), user.tenantId(), user.role());
    }

    private Agent seedAgent(Tenant tenant, String name) {
        return agentRepository.save(new Agent(AgentId.newId(), tenant.id(), name,
                "https://bailey.com", "chave", "segredo", AgentStatus.CONNECTED));
    }

    private void seedActivity(Agent agent, String type, Instant occurredAt) {
        activityRepository.save(new Activity(agent.id(), "evt-" + java.util.UUID.randomUUID(), type,
                "{}", occurredAt));
    }

    @Test
    void metricasDoAgenteContamPorTipoNoPeriodo() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        Agent agent = seedAgent(tenant, "Recepcao");
        String token = tokenFor(tenant);

        seedActivity(agent, "lead.qualified", Instant.parse("2026-12-01T10:00:00Z"));
        seedActivity(agent, "lead.qualified", Instant.parse("2026-12-02T10:00:00Z"));
        seedActivity(agent, "conversation.closed", Instant.parse("2026-12-02T11:00:00Z"));
        seedActivity(agent, "lead.qualified", Instant.parse("2026-11-01T10:00:00Z"));

        mockMvc.perform(get("/v1/agents/" + agent.id().value() + "/metrics")
                        .header("Authorization", "Bearer " + token)
                        .param("from", "2026-12-01T00:00:00Z")
                        .param("to", "2026-12-03T00:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts['lead.qualified']").value(2))
                .andExpect(jsonPath("$.counts['conversation.closed']").value(1));
    }

    @Test
    void naoVeMetricasDeAgenteDeOutroTenant() throws Exception {
        Tenant tenantA = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica A"));
        Tenant tenantB = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica B"));
        Agent agentA = seedAgent(tenantA, "Recepcao A");
        seedActivity(agentA, "lead.qualified", Instant.parse("2026-12-01T10:00:00Z"));
        String tokenB = tokenFor(tenantB);

        mockMvc.perform(get("/v1/agents/" + agentA.id().value() + "/metrics")
                        .header("Authorization", "Bearer " + tokenB)
                        .param("from", "2026-12-01T00:00:00Z")
                        .param("to", "2026-12-03T00:00:00Z"))
                .andExpect(status().isNotFound());
    }

    @Test
    void metricasDoTenantAgregamTodosOsAgentes() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        Agent agent1 = seedAgent(tenant, "Recepcao");
        Agent agent2 = seedAgent(tenant, "Financeiro");
        String token = tokenFor(tenant);

        seedActivity(agent1, "lead.qualified", Instant.parse("2026-12-01T10:00:00Z"));
        seedActivity(agent2, "lead.qualified", Instant.parse("2026-12-01T12:00:00Z"));
        seedActivity(agent2, "handoff.requested", Instant.parse("2026-12-01T13:00:00Z"));

        mockMvc.perform(get("/v1/tenants/me/metrics")
                        .header("Authorization", "Bearer " + token)
                        .param("from", "2026-12-01T00:00:00Z")
                        .param("to", "2026-12-02T00:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts['lead.qualified']").value(2))
                .andExpect(jsonPath("$.counts['handoff.requested']").value(1));
    }
}
