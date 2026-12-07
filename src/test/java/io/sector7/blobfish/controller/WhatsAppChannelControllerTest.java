package io.sector7.blobfish.controller;

import io.sector7.blobfish.domain.Agent;
import io.sector7.blobfish.domain.AgentId;
import io.sector7.blobfish.domain.AgentStatus;
import io.sector7.blobfish.domain.Role;
import io.sector7.blobfish.domain.Tenant;
import io.sector7.blobfish.domain.TenantId;
import io.sector7.blobfish.domain.User;
import io.sector7.blobfish.domain.UserId;
import io.sector7.blobfish.repository.AgentRepository;
import io.sector7.blobfish.repository.TenantRepository;
import io.sector7.blobfish.repository.UserRepository;
import io.sector7.blobfish.security.JwtService;
import io.sector7.blobfish.support.AbstractIntegrationTest;
import io.sector7.blobfish.support.FakeBaileyProvisioner;
import io.sector7.blobfish.support.FakeMetaGraphClient;
import io.sector7.blobfish.support.FakeMetaGraphClientConfig;
import io.sector7.blobfish.support.FakeProvisioningConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import({FakeMetaGraphClientConfig.class, FakeProvisioningConfig.class})
class WhatsAppChannelControllerTest extends AbstractIntegrationTest {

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
    private FakeMetaGraphClient metaGraphClient;

    @Autowired
    private FakeBaileyProvisioner baileyProvisioner;

    @BeforeEach
    void resetFakes() {
        metaGraphClient.reset();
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

    private String requestBody() {
        return """
                {"code":"code-do-embedded-signup","phone_number_id":"phone-123","waba_id":"waba-456"}
                """;
    }

    @Test
    void conectaOCanalTrocaOCodeEAssinaOAppNaWaba() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);
        Agent agent = seedAgent(tenant, true);

        mockMvc.perform(post("/v1/agents/" + agent.id().value() + "/channels/whatsapp-cloud")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(requestBody()))
                .andExpect(status().isCreated());

        assertThat(metaGraphClient.exchangeCodeForTokenCalls()).containsExactly("code-do-embedded-signup");
        assertThat(metaGraphClient.subscribeAppWabaIds()).containsExactly("waba-456");

        Agent reloaded = agentRepository.findById(agent.id().value()).orElseThrow();
        assertThat(reloaded.whatsAppPhoneNumberId()).isEqualTo("phone-123");
        assertThat(reloaded.whatsAppWabaId()).isEqualTo("waba-456");
        assertThat(reloaded.whatsAppAccessToken()).isNotBlank();
        assertThat(reloaded.whatsAppVerifyToken()).isNotBlank();
        assertThat(reloaded.whatsAppChannelEnabled()).isTrue();

        assertThat(baileyProvisioner.reconfigureCalls()).hasSize(1);
        var reconfigureRequest = baileyProvisioner.reconfigureCalls().get(0);
        assertThat(reconfigureRequest.agentId()).isEqualTo(agent.id().value().toString());
        assertThat(reconfigureRequest.appEnvironment())
                .containsEntry("WHATSAPP_ENABLED", "true")
                .containsEntry("WHATSAPP_PHONE_NUMBER_ID", "phone-123")
                .containsEntry("WHATSAPP_WABA_ID", "waba-456");

        mockMvc.perform(get("/v1/agents/" + agent.id().value()).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.whatsapp_channel_enabled").value(true));
    }

    @Test
    void falhaAoReconfigurarABaileyDevolve502() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);
        Agent agent = seedAgent(tenant, true);
        baileyProvisioner.rejectNextReconfigure();

        mockMvc.perform(post("/v1/agents/" + agent.id().value() + "/channels/whatsapp-cloud")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(requestBody()))
                .andExpect(status().isBadGateway());

        assertThat(baileyProvisioner.reconfigureCalls()).hasSize(1);
    }

    @Test
    void naoPermiteConectarAgenteNaoProvisionado() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);
        Agent agent = seedAgent(tenant, false);

        mockMvc.perform(post("/v1/agents/" + agent.id().value() + "/channels/whatsapp-cloud")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(requestBody()))
                .andExpect(status().isUnprocessableEntity());

        assertThat(metaGraphClient.exchangeCodeForTokenCalls()).isEmpty();
    }

    @Test
    void naoPermiteConectarDuasVezes() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);
        Agent agent = seedAgent(tenant, true);

        mockMvc.perform(post("/v1/agents/" + agent.id().value() + "/channels/whatsapp-cloud")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(requestBody()))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/v1/agents/" + agent.id().value() + "/channels/whatsapp-cloud")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(requestBody()))
                .andExpect(status().isConflict());

        assertThat(metaGraphClient.exchangeCodeForTokenCalls()).hasSize(1);
    }

    @Test
    void falhaAoTrocarOCodeDevolve502ENaoSalvaCredencial() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);
        Agent agent = seedAgent(tenant, true);
        metaGraphClient.rejectNextExchange();

        mockMvc.perform(post("/v1/agents/" + agent.id().value() + "/channels/whatsapp-cloud")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(requestBody()))
                .andExpect(status().isBadGateway());

        Agent reloaded = agentRepository.findById(agent.id().value()).orElseThrow();
        assertThat(reloaded.whatsAppPhoneNumberId()).isNull();
    }

    @Test
    void naoPermiteConectarAgenteDeOutroTenant() throws Exception {
        Tenant tenantA = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica A"));
        Tenant tenantB = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica B"));
        String tokenB = tokenFor(tenantB);
        Agent agentA = seedAgent(tenantA, true);

        mockMvc.perform(post("/v1/agents/" + agentA.id().value() + "/channels/whatsapp-cloud")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType("application/json")
                        .content(requestBody()))
                .andExpect(status().isNotFound());

        assertThat(metaGraphClient.exchangeCodeForTokenCalls()).isEmpty();
    }

    @Test
    void semTokenDevolve401() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        Agent agent = seedAgent(tenant, true);

        mockMvc.perform(post("/v1/agents/" + agent.id().value() + "/channels/whatsapp-cloud")
                        .contentType("application/json")
                        .content(requestBody()))
                .andExpect(status().isUnauthorized());
    }
}
