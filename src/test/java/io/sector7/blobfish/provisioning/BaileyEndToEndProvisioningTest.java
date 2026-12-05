package io.sector7.blobfish.provisioning;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Teste de ponta a ponta do M2 (e, no segundo metodo, do M3) contra a
 * imagem REAL da Bailey (`ghcr.io/codethebasics/bailey:develop`,
 * ~770MB) via Docker de verdade - diferente de
 * DockerCliBaileyProvisionerTest, que usa `postgres:17-alpine` como
 * stand-in do "app" pra nao depender dessa imagem pesada em todo
 * `mvn verify`. O primeiro metodo prova que o pipeline de
 * provisionamento funciona contra o artefato real: sobe postgres + o
 * app de verdade, Flyway migra, BotBootstrap semeia a tabela `bots`,
 * monta o config por agente via volume, e o `/actuator/health`
 * responde saudavel de verdade.
 *
 * <p><b>Limitacao conhecida, deliberada:</b> nao exercita o smoke test
 * (POST /v1/messages) nem a entrega de webhook - ambos dependem de
 * credenciais reais da Anthropic/OpenAI (pra processar uma mensagem
 * de verdade) e de uma URL de callback alcancavel pela Bailey, que
 * nao existem neste ambiente de teste. Essas duas etapas continuam
 * cobertas por fakes em {@code AgentControllerTest}
 * (orquestracao/decisoes de negocio) - a prova de que a chamada HTTP
 * em si funciona fica pros testes de {@code HttpBaileySmokeTester}
 * e {@code RestClientBaileyClient} quando/se um ambiente com
 * credenciais reais estiver disponivel (IMPLEMENTATION_CHECKLIST.md).
 *
 * <p><b>Escopo do teste de ponta a ponta do M3</b> (Evolution/WhatsApp
 * Cloud, decidido no checklist): "real até onde dá, fake no canal" -
 * mesmo tratamento do M2. O segundo metodo prova a parte que pode ser
 * real neste ambiente - {@code BaileyProvisioner#reconfigure} contra a
 * imagem real, com env de canal (merge preservando as chaves de IA,
 * container app recriado na mesma porta, postgres intocado,
 * {@code /actuator/health} saudavel depois). A Evolution/Meta em si
 * continuam fake (nenhuma instance/numero real pareado) - isso exige
 * um numero de WhatsApp de teste e conta Meta verificada, que nao
 * existem neste ambiente; a prova de que a chamada HTTP em si funciona
 * fica pros testes de {@code RestClientEvolutionClient}/
 * {@code RestClientMetaGraphClient} (servidor fake, nao Evolution/Meta
 * de verdade) e a orquestracao de negocio fica pros fakes em
 * {@code EvolutionChannelControllerTest}/{@code WhatsAppChannelControllerTest}.
 */
class BaileyEndToEndProvisioningTest {

    private final BaileyProvisioningProperties properties = new BaileyProvisioningProperties(
            "ghcr.io/codethebasics/bailey", System.getProperty("java.io.tmpdir") + "/blobfish-e2e-test-configs", "develop");
    private final DockerCliBaileyProvisioner provisioner = new DockerCliBaileyProvisioner(properties);
    private final HttpBaileyHealthChecker healthChecker = new HttpBaileyHealthChecker();
    private final AgentConfigFileGenerator configFileGenerator = new AgentConfigFileGenerator(properties);
    private final ProvisioningCredentialsGenerator credentialsGenerator = new ProvisioningCredentialsGenerator();

    private String agentId;

    @AfterEach
    void cleanup() {
        if (agentId != null) {
            provisioner.deprovision(agentId);
        }
    }

    @Test
    void provisionaAImagemRealDaBaileyEElaFicaSaudavel() throws Exception {
        agentId = "e2e-" + UUID.randomUUID();

        ProvisioningCredentials credentials = credentialsGenerator.generate("chave-anthropic-de-teste", "chave-openai-de-teste");
        var configFile = configFileGenerator.write(agentId, agentId, "Agente de teste ponta a ponta", null);

        Map<String, String> appEnvironment = new HashMap<>(credentials.appEnvironment());
        appEnvironment.put("SPRING_CONFIG_ADDITIONAL_LOCATION", "file:" + AgentConfigFileGenerator.CONTAINER_MOUNT_PATH);

        ProvisioningRequest request = new ProvisioningRequest(
                agentId, properties.defaultImageTag(), credentials.dbPassword(), appEnvironment,
                Map.of(configFile.toAbsolutePath().toString(), AgentConfigFileGenerator.CONTAINER_MOUNT_PATH));

        ProvisionedBaileyInstance instance = provisioner.provision(request);

        // timeout maior que o default - app real (Spring Boot completo
        // + migracoes Flyway + BotBootstrap) demora mais pra subir do
        // que o stand-in leve usado em DockerCliBaileyProvisionerTest.
        healthChecker.waitUntilHealthy(instance.baseUrl(), Duration.ofSeconds(90));

        assertThat(isContainerRunning("blobfish-agent-" + agentId + "-app")).isTrue();
        assertThat(isContainerRunning("blobfish-agent-" + agentId + "-postgres")).isTrue();

        // prova que o config por agente foi montado de verdade no app real, nao so no stand-in
        String mountedConfig = docker("exec", "blobfish-agent-" + agentId + "-app",
                "cat", AgentConfigFileGenerator.CONTAINER_MOUNT_PATH);
        assertThat(mountedConfig).contains("id: \"" + agentId + "\"");
    }

    @Test
    void reconfiguraAImagemRealDaBaileyComEnvDeCanalEElaContinuaSaudavel() throws Exception {
        agentId = "e2e-reconfig-" + UUID.randomUUID();

        ProvisioningCredentials credentials = credentialsGenerator.generate("chave-anthropic-de-teste", "chave-openai-de-teste");
        var configFile = configFileGenerator.write(agentId, agentId, "Agente de teste ponta a ponta", null);

        Map<String, String> appEnvironment = new HashMap<>(credentials.appEnvironment());
        appEnvironment.put("SPRING_CONFIG_ADDITIONAL_LOCATION", "file:" + AgentConfigFileGenerator.CONTAINER_MOUNT_PATH);

        ProvisioningRequest provisionRequest = new ProvisioningRequest(
                agentId, properties.defaultImageTag(), credentials.dbPassword(), appEnvironment,
                Map.of(configFile.toAbsolutePath().toString(), AgentConfigFileGenerator.CONTAINER_MOUNT_PATH));

        ProvisionedBaileyInstance original = provisioner.provision(provisionRequest);
        healthChecker.waitUntilHealthy(original.baseUrl(), Duration.ofSeconds(90));

        String postgresContainer = "blobfish-agent-" + agentId + "-postgres";
        String appContainer = "blobfish-agent-" + agentId + "-app";
        String postgresIdAntes = docker("inspect", "-f", "{{.Id}}", postgresContainer).trim();

        // simula o env que EvolutionChannelService/WhatsAppChannelService
        // mandariam depois de um pareamento/Embedded Signup real - sem
        // Evolution/Meta de verdade aqui (ver javadoc da classe), so
        // prova que a Bailey real aceita e sobe de novo com esse env via
        // o mesmo BaileyProvisioner#reconfigure que os dois servicos usam.
        Map<String, String> channelEnvironment = Map.of(
                "EVOLUTION_ENABLED", "true",
                "EVOLUTION_BASE_URL", "http://evolution.fake.test",
                "EVOLUTION_INSTANCE_NAME", agentId,
                "EVOLUTION_API_KEY", "chave-evolution-fake-de-teste");

        ProvisioningRequest reconfigureRequest = new ProvisioningRequest(
                agentId, properties.defaultImageTag(), "ignorado-pelo-reconfigure", channelEnvironment,
                Map.of(configFileGenerator.resolvePath(agentId).toAbsolutePath().toString(), AgentConfigFileGenerator.CONTAINER_MOUNT_PATH));

        ProvisionedBaileyInstance reconfigured = provisioner.reconfigure(reconfigureRequest);
        healthChecker.waitUntilHealthy(reconfigured.baseUrl(), Duration.ofSeconds(90));

        assertThat(reconfigured.appPort()).isEqualTo(original.appPort());
        assertThat(docker("inspect", "-f", "{{.Id}}", postgresContainer).trim()).isEqualTo(postgresIdAntes);
        assertThat(isContainerRunning(appContainer)).isTrue();

        String appEnvAfter = docker("inspect", "-f", "{{json .Config.Env}}", appContainer);
        assertThat(appEnvAfter).contains("EVOLUTION_ENABLED=true", "ANTHROPIC_API_KEY=chave-anthropic-de-teste");
    }

    private static boolean isContainerRunning(String name) throws IOException, InterruptedException {
        return "true".equals(docker("inspect", "-f", "{{.State.Running}}", name).trim());
    }

    private static String docker(String... args) throws IOException, InterruptedException {
        var command = new java.util.ArrayList<String>();
        command.add("docker");
        command.addAll(java.util.List.of(args));
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes());
        process.waitFor();
        return output;
    }
}
