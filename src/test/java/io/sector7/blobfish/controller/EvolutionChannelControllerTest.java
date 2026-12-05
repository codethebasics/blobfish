package io.sector7.blobfish.controller;

import io.sector7.blobfish.domain.Agent;
import io.sector7.blobfish.domain.AgentId;
import io.sector7.blobfish.domain.AgentStatus;
import io.sector7.blobfish.domain.Role;
import io.sector7.blobfish.domain.Tenant;
import io.sector7.blobfish.domain.TenantId;
import io.sector7.blobfish.domain.User;
import io.sector7.blobfish.domain.UserId;
import io.sector7.blobfish.evolution.EvolutionConnectionState;
import io.sector7.blobfish.repository.AgentRepository;
import io.sector7.blobfish.repository.TenantRepository;
import io.sector7.blobfish.repository.UserRepository;
import io.sector7.blobfish.security.JwtService;
import io.sector7.blobfish.support.AbstractIntegrationTest;
import io.sector7.blobfish.support.FakeBaileyProvisioner;
import io.sector7.blobfish.support.FakeEvolutionClient;
import io.sector7.blobfish.support.FakeEvolutionClientConfig;
import io.sector7.blobfish.support.FakeProvisioningConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import({FakeEvolutionClientConfig.class, FakeProvisioningConfig.class})
class EvolutionChannelControllerTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AgentRepository agentRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private FakeEvolutionClient evolutionClient;

    @Autowired
    private FakeBaileyProvisioner baileyProvisioner;

    @BeforeEach
    void resetFakes() {
        evolutionClient.reset();
        baileyProvisioner.reset();
    }

    private String tokenFor(Tenant tenant) {
        User user = new User(UserId.newId(), tenant.id(),
                "operador-" + tenant.id().value() + "@teste.com",
                passwordEncoder.encode("qualquer"), Role.OPERATOR);
        userRepository.save(user);
        return jwtService.issue(user.id(), user.tenantId(), user.role());
    }

    private Agent seedAgent(Tenant tenant, boolean provisioned) {
        Agent agent = new Agent(AgentId.newId(), tenant.id(), "Recepcao", "http://localhost:9999",
                "chave-bailey", "segredo-webhook", AgentStatus.CONNECTED, null, provisioned);
        return agentRepository.save(agent);
    }

    @Test
    void iniciaPareamentoCriaInstanceEDevolveQrSemExporApiKey() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);
        Agent agent = seedAgent(tenant, true);

        mockMvc.perform(post("/v1/agents/" + agent.id().value() + "/channels/evolution")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.instance_name").value(agent.id().value().toString()))
                .andExpect(jsonPath("$.qr_code_base64").isNotEmpty())
                .andExpect(jsonPath("$.api_key").doesNotExist())
                .andExpect(jsonPath("$.hash").doesNotExist());

        assertThat(evolutionClient.createInstanceCalls()).containsExactly(agent.id().value().toString());

        Agent reloaded = agentRepository.findById(agent.id().value()).orElseThrow();
        assertThat(reloaded.evolutionInstanceName()).isEqualTo(agent.id().value().toString());
        assertThat(reloaded.evolutionApiKey()).isNotBlank();
    }

    @Test
    void naoPermiteParearAgenteNaoProvisionado() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);
        Agent agent = seedAgent(tenant, false);

        mockMvc.perform(post("/v1/agents/" + agent.id().value() + "/channels/evolution")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());

        assertThat(evolutionClient.createInstanceCalls()).isEmpty();
    }

    @Test
    void naoPermiteParearDuasVezes() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);
        Agent agent = seedAgent(tenant, true);

        mockMvc.perform(post("/v1/agents/" + agent.id().value() + "/channels/evolution")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/v1/agents/" + agent.id().value() + "/channels/evolution")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict());

        assertThat(evolutionClient.createInstanceCalls()).hasSize(1);
    }

    @Test
    void naoPermiteParearAgenteDeOutroTenant() throws Exception {
        Tenant tenantA = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica A"));
        Tenant tenantB = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica B"));
        String tokenB = tokenFor(tenantB);
        Agent agentA = seedAgent(tenantA, true);

        mockMvc.perform(post("/v1/agents/" + agentA.id().value() + "/channels/evolution")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        assertThat(evolutionClient.createInstanceCalls()).isEmpty();
    }

    @Test
    void semTokenDevolve401() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        Agent agent = seedAgent(tenant, true);

        mockMvc.perform(post("/v1/agents/" + agent.id().value() + "/channels/evolution"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void consultarStatusAntesDeIniciarPareamentoDevolve422() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);
        Agent agent = seedAgent(tenant, true);

        mockMvc.perform(get("/v1/agents/" + agent.id().value() + "/channels/evolution")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void consultarStatusAindaConectandoNaoReconfiguraABailey() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);
        Agent agent = seedAgent(tenant, true);

        mockMvc.perform(post("/v1/agents/" + agent.id().value() + "/channels/evolution")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated());

        evolutionClient.nextConnectionStateWillBe(EvolutionConnectionState.CONNECTING);

        mockMvc.perform(get("/v1/agents/" + agent.id().value() + "/channels/evolution")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.connection_state").value("CONNECTING"))
                .andExpect(jsonPath("$.channel_enabled").value(false));

        assertThat(baileyProvisioner.reconfigureCalls()).isEmpty();
    }

    @Test
    void consultarStatusAoAbrirReconfiguraABaileyEHabilitaOCanal() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);
        Agent agent = seedAgent(tenant, true);

        mockMvc.perform(post("/v1/agents/" + agent.id().value() + "/channels/evolution")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated());

        evolutionClient.nextConnectionStateWillBe(EvolutionConnectionState.OPEN);

        mockMvc.perform(get("/v1/agents/" + agent.id().value() + "/channels/evolution")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.connection_state").value("OPEN"))
                .andExpect(jsonPath("$.channel_enabled").value(true));

        assertThat(baileyProvisioner.reconfigureCalls()).hasSize(1);
        var reconfigureRequest = baileyProvisioner.reconfigureCalls().get(0);
        assertThat(reconfigureRequest.agentId()).isEqualTo(agent.id().value().toString());
        assertThat(reconfigureRequest.appEnvironment())
                .containsEntry("EVOLUTION_ENABLED", "true")
                .containsEntry("EVOLUTION_INSTANCE_NAME", agent.id().value().toString());

        Agent reloaded = agentRepository.findById(agent.id().value()).orElseThrow();
        assertThat(reloaded.evolutionChannelEnabled()).isTrue();
    }

    @Test
    void consultarStatusDepoisDeHabilitadoNaoReconfiguraDeNovo() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);
        Agent agent = seedAgent(tenant, true);

        mockMvc.perform(post("/v1/agents/" + agent.id().value() + "/channels/evolution")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated());

        evolutionClient.nextConnectionStateWillBe(EvolutionConnectionState.OPEN);

        mockMvc.perform(get("/v1/agents/" + agent.id().value() + "/channels/evolution")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/v1/agents/" + agent.id().value() + "/channels/evolution")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.channel_enabled").value(true));

        assertThat(baileyProvisioner.reconfigureCalls()).hasSize(1);
    }

    @Test
    void desconectaOCanalRemoveAInstanceEVoltaOAgenteAoEstadoNaoPareado() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);
        Agent agent = seedAgent(tenant, true);

        mockMvc.perform(post("/v1/agents/" + agent.id().value() + "/channels/evolution")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated());

        mockMvc.perform(delete("/v1/agents/" + agent.id().value() + "/channels/evolution")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        assertThat(evolutionClient.deleteInstanceCalls()).containsExactly(agent.id().value().toString());

        Agent reloaded = agentRepository.findById(agent.id().value()).orElseThrow();
        assertThat(reloaded.evolutionInstanceName()).isNull();
        assertThat(reloaded.evolutionApiKey()).isNull();
        assertThat(reloaded.evolutionChannelEnabled()).isFalse();
    }

    @Test
    void desconectarSemPareamentoIniciadoDevolve422() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);
        Agent agent = seedAgent(tenant, true);

        mockMvc.perform(delete("/v1/agents/" + agent.id().value() + "/channels/evolution")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());

        assertThat(evolutionClient.deleteInstanceCalls()).isEmpty();
    }

    @Test
    void desconectarDesconectaORegistroLocalMesmoSeARemocaoNaEvolutionFalhar() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);
        Agent agent = seedAgent(tenant, true);

        mockMvc.perform(post("/v1/agents/" + agent.id().value() + "/channels/evolution")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated());

        evolutionClient.rejectNextDelete();

        mockMvc.perform(delete("/v1/agents/" + agent.id().value() + "/channels/evolution")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        Agent reloaded = agentRepository.findById(agent.id().value()).orElseThrow();
        assertThat(reloaded.evolutionInstanceName()).isNull();
    }
}
