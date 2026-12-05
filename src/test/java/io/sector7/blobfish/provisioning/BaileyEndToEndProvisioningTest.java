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
 * Teste de ponta a ponta do M2 contra a imagem REAL da Bailey
 * (`ghcr.io/codethebasics/bailey:develop`, ~770MB) via Docker de
 * verdade - diferente de DockerCliBaileyProvisionerTest, que usa
 * `postgres:17-alpine` como stand-in do "app" pra nao depender dessa
 * imagem pesada em todo `mvn verify`. Este teste prova especificamente
 * que o pipeline funciona contra o artefato real: sobe postgres + o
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
