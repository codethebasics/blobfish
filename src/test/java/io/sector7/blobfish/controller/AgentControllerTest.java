package io.sector7.blobfish.controller;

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
import io.sector7.blobfish.support.FakeBaileyClient;
import io.sector7.blobfish.support.FakeBaileyClientConfig;
import io.sector7.blobfish.support.FakeBaileyHealthChecker;
import io.sector7.blobfish.support.FakeBaileyProvisioner;
import io.sector7.blobfish.support.FakeBaileySmokeTester;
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

@Import({FakeBaileyClientConfig.class, FakeProvisioningConfig.class, FakeEvolutionClientConfig.class})
class AgentControllerTest extends AbstractIntegrationTest {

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
    private FakeBaileyClient baileyClient;

    @Autowired
    private FakeBaileyProvisioner baileyProvisioner;

    @Autowired
    private FakeBaileyHealthChecker baileyHealthChecker;

    @Autowired
    private FakeBaileySmokeTester baileySmokeTester;

    @Autowired
    private FakeEvolutionClient evolutionClient;

    @BeforeEach
    void resetFakes() {
        baileyClient.reset();
        baileyProvisioner.reset();
        baileyHealthChecker.reset();
        baileySmokeTester.reset();
        evolutionClient.reset();
    }

    private String tokenFor(Tenant tenant) {
        User user = new User(UserId.newId(), tenant.id(),
                "operador-" + tenant.id().value() + "@teste.com",
                passwordEncoder.encode("qualquer"), Role.OPERATOR);
        userRepository.save(user);
        return jwtService.issue(user.id(), user.tenantId(), user.role());
    }

    @Test
    void criaAgenteEAssinaWebhookNaBailey() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);

        mockMvc.perform(post("/v1/agents")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("""
                                {"name":"Recepcao","base_url":"https://bailey.clinicasorriso.com","api_key_bailey":"chave-valida"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONNECTED"))
                .andExpect(jsonPath("$.name").value("Recepcao"))
                .andExpect(jsonPath("$.provisioned").value(false))
                .andExpect(jsonPath("$.whatsapp_channel_enabled").value(false));

        assertThat(baileyClient.calls()).hasSize(1);
        assertThat(baileyClient.calls().getFirst().apiKeyBailey()).isEqualTo("chave-valida");
    }

    @Test
    void chaveSemEscopoDevolve422ENaoSalvaAgente() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);
        baileyClient.rejectNextSubscriptionAsUnauthorized();

        mockMvc.perform(post("/v1/agents")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("""
                                {"name":"Recepcao","base_url":"https://bailey.clinicasorriga.com","api_key_bailey":"chave-sem-escopo"}
                                """))
                .andExpect(status().isUnprocessableEntity());

        assertThat(agentRepository.findAllByTenantId(tenant.id().value())).isEmpty();
    }

    @Test
    void semTokenDevolve401() throws Exception {
        mockMvc.perform(get("/v1/agents"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tenantNaoVeAgenteDeOutroTenant() throws Exception {
        Tenant tenantA = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica A"));
        Tenant tenantB = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica B"));
        String tokenA = tokenFor(tenantA);
        String tokenB = tokenFor(tenantB);

        String agentIdJson = mockMvc.perform(post("/v1/agents")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType("application/json")
                        .content("""
                                {"name":"Recepcao A","base_url":"https://bailey-a.com","api_key_bailey":"chave-a"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String agentId = agentIdJson.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(get("/v1/agents").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        mockMvc.perform(get("/v1/agents/" + agentId).header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/v1/agents/" + agentId).header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/v1/agents/" + agentId).header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
    }

    @Test
    void deletaAgenteDoProprioTenantECancelaWebhookNaBailey() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);

        String response = mockMvc.perform(post("/v1/agents")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("""
                                {"name":"Recepcao","base_url":"https://bailey.com","api_key_bailey":"chave"}
                                """))
                .andReturn().getResponse().getContentAsString();
        String agentId = response.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(delete("/v1/agents/" + agentId).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/v1/agents/" + agentId).header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        assertThat(baileyClient.unsubscribeCalls()).hasSize(1);
        assertThat(baileyClient.unsubscribeCalls().getFirst().apiKeyBailey()).isEqualTo("chave");
        assertThat(baileyClient.unsubscribeCalls().getFirst().subscriptionId()).isEqualTo("sub-1");
        // agente registrado manualmente - nao provisionado pelo Blobfish, nao deve derrubar container nenhum
        assertThat(baileyProvisioner.deprovisionedAgentIds()).isEmpty();
    }

    @Test
    void deletaAgenteMesmoQuandoBaileyRecusaOCancelamentoDoWebhook() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);

        String response = mockMvc.perform(post("/v1/agents")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("""
                                {"name":"Recepcao","base_url":"https://bailey.com","api_key_bailey":"chave"}
                                """))
                .andReturn().getResponse().getContentAsString();
        String agentId = response.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        baileyClient.rejectNextUnsubscribe();

        mockMvc.perform(delete("/v1/agents/" + agentId).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/v1/agents/" + agentId).header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void criaAgenteProvisionadoProvisionaChecaSaudeEAssinaWebhook() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);

        String response = mockMvc.perform(post("/v1/agents")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("""
                                {"name":"Recepcao","anthropic_api_key":"chave-anthropic","openai_api_key":"chave-openai"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONNECTED"))
                .andExpect(jsonPath("$.provisioned").value(true))
                .andReturn().getResponse().getContentAsString();
        String agentId = response.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        assertThat(baileyProvisioner.provisionCalls()).hasSize(1);
        var request = baileyProvisioner.provisionCalls().getFirst();
        assertThat(request.agentId()).isEqualTo(agentId);
        assertThat(request.appEnvironment()).containsEntry("ANTHROPIC_API_KEY", "chave-anthropic");
        assertThat(request.appEnvironment()).containsEntry("OPENAI_API_KEY", "chave-openai");
        assertThat(request.appEnvironment()).containsKey("BAILEY_SECURITY_BOOTSTRAP_API_KEY");
        assertThat(request.volumeMounts()).containsValue("/config/bot.yml");

        assertThat(baileyHealthChecker.checkedBaseUrls()).hasSize(1);

        assertThat(baileyClient.calls()).hasSize(1);
        String bootstrapKeyUsado = baileyClient.calls().getFirst().apiKeyBailey();
        assertThat(request.appEnvironment()).containsEntry("BAILEY_SECURITY_BOOTSTRAP_API_KEY", bootstrapKeyUsado);

        assertThat(baileySmokeTester.calls()).hasSize(1);
        assertThat(baileySmokeTester.calls().getFirst().botId()).isEqualTo(agentId);
        assertThat(baileySmokeTester.calls().getFirst().apiKeyBailey()).isEqualTo(bootstrapKeyUsado);
    }

    @Test
    void smokeTestFalhoMarcaAgenteComoFailedMasMantemORegistro() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);
        baileySmokeTester.rejectNextVerify();

        String response = mockMvc.perform(post("/v1/agents")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("""
                                {"name":"Recepcao","anthropic_api_key":"chave-anthropic","openai_api_key":"chave-openai"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andReturn().getResponse().getContentAsString();
        String agentId = response.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        // webhook ja tinha sido assinado antes do smoke test - nao desfaz nada
        assertThat(baileyClient.calls()).hasSize(1);
        assertThat(baileyProvisioner.deprovisionedAgentIds()).isEmpty();

        mockMvc.perform(get("/v1/agents/" + agentId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));
    }

    @Test
    void criarAgenteProvisionadoSemChavesDeIaDevolve422ENaoProvisionaNada() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);

        mockMvc.perform(post("/v1/agents")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("""
                                {"name":"Recepcao"}
                                """))
                .andExpect(status().isUnprocessableEntity());

        assertThat(baileyProvisioner.provisionCalls()).isEmpty();
        assertThat(agentRepository.findAllByTenantId(tenant.id().value())).isEmpty();
    }

    @Test
    void falhaNoProvisionamentoDevolve502ENaoSalvaAgente() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);
        baileyProvisioner.rejectNextProvision();

        mockMvc.perform(post("/v1/agents")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("""
                                {"name":"Recepcao","anthropic_api_key":"chave-anthropic","openai_api_key":"chave-openai"}
                                """))
                .andExpect(status().isBadGateway());

        assertThat(agentRepository.findAllByTenantId(tenant.id().value())).isEmpty();
        assertThat(baileyClient.calls()).isEmpty();
    }

    @Test
    void falhaNoHealthCheckDesprovisionaENaoSalvaAgente() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);
        baileyHealthChecker.rejectNextCheck();

        mockMvc.perform(post("/v1/agents")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("""
                                {"name":"Recepcao","anthropic_api_key":"chave-anthropic","openai_api_key":"chave-openai"}
                                """))
                .andExpect(status().isBadGateway());

        String agentId = baileyProvisioner.provisionCalls().getFirst().agentId();
        assertThat(baileyProvisioner.deprovisionedAgentIds()).containsExactly(agentId);
        assertThat(agentRepository.findAllByTenantId(tenant.id().value())).isEmpty();
        assertThat(baileyClient.calls()).isEmpty();
    }

    @Test
    void deletaAgenteProvisionadoTambemDerrubaOContainer() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);

        String response = mockMvc.perform(post("/v1/agents")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("""
                                {"name":"Recepcao","anthropic_api_key":"chave-anthropic","openai_api_key":"chave-openai"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String agentId = response.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        assertThat(baileyProvisioner.deprovisionedAgentIds()).isEmpty(); // nada ainda, so criado

        mockMvc.perform(delete("/v1/agents/" + agentId).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        assertThat(baileyProvisioner.deprovisionedAgentIds()).containsExactly(agentId);
        assertThat(baileyClient.unsubscribeCalls()).hasSize(1);

        mockMvc.perform(get("/v1/agents/" + agentId).header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletaAgenteComCanalEvolutionConectadoTambemRemoveAInstance() throws Exception {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        String token = tokenFor(tenant);

        String response = mockMvc.perform(post("/v1/agents")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content("""
                                {"name":"Recepcao","anthropic_api_key":"chave-anthropic","openai_api_key":"chave-openai"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String agentId = response.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(post("/v1/agents/" + agentId + "/channels/evolution")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated());

        mockMvc.perform(delete("/v1/agents/" + agentId).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        assertThat(evolutionClient.deleteInstanceCalls()).containsExactly(agentId);
    }
}
