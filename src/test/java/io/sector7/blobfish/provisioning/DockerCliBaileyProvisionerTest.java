package io.sector7.blobfish.provisioning;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Contra o Docker real desta maquina (sem fake) - o unico jeito de
 * provar que a orquestracao de containers funciona de verdade. Usa
 * "postgres:17-alpine" como imagem do container "app" (em vez da
 * imagem real da Bailey, ~770MB) so pra provar a mecanica de rede/
 * portas/env vars sem depender de pull pesado em todo mvn verify - a
 * imagem real so entra no smoke test de ponta a ponta (item futuro do
 * M2).
 */
class DockerCliBaileyProvisionerTest {

    private final BaileyProvisioningProperties properties = new BaileyProvisioningProperties("postgres", System.getProperty("java.io.tmpdir"), "17-alpine");
    private final DockerCliBaileyProvisioner provisioner = new DockerCliBaileyProvisioner(properties);

    @TempDir
    Path tempDir;

    private String agentId;

    @AfterEach
    void cleanup() {
        if (agentId != null) {
            provisioner.deprovision(agentId);
        }
    }

    @Test
    void provisionaDoisContainersEmNetworkIsoladaEDevolveAsPortas() throws Exception {
        agentId = newAgentId();

        // appStandinEnv: o stand-in "app" tambem e postgres:17-alpine (ver
        // javadoc da classe) - sem POSTGRES_PASSWORD ele morre na subida
        // em vez de ficar rodando, diferente do app real da Bailey.
        ProvisionedBaileyInstance instance = provisioner.provision(
                new ProvisioningRequest(agentId, "17-alpine", "senha-de-teste", appStandinEnv()));

        assertThat(instance.agentId()).isEqualTo(agentId);
        assertThat(instance.baseUrl()).isEqualTo("http://localhost:" + instance.appPort());
        assertThat(instance.appPort()).isNotEqualTo(instance.dbPort());

        assertThat(isContainerRunning("blobfish-agent-" + agentId + "-postgres")).isTrue();
        assertThat(isContainerRunning("blobfish-agent-" + agentId + "-app")).isTrue();
    }

    @Test
    void deprovisionaRemoveContainersENetwork() throws Exception {
        agentId = newAgentId();
        provisioner.provision(new ProvisioningRequest(agentId, "17-alpine", "senha-de-teste", appStandinEnv()));

        provisioner.deprovision(agentId);

        assertThat(containerExists("blobfish-agent-" + agentId + "-postgres")).isFalse();
        assertThat(containerExists("blobfish-agent-" + agentId + "-app")).isFalse();
        assertThat(networkExists("blobfish-agent-" + agentId)).isFalse();

        agentId = null; // ja limpo, nao precisa do @AfterEach
    }

    @Test
    void agentIdInvalidoLancaExcecaoSemChamarDocker() {
        assertThatThrownBy(() -> provisioner.provision(
                new ProvisioningRequest("agente com espaco", "17-alpine", "senha", Map.of())))
                .isInstanceOf(BaileyProvisioningException.class);
    }

    @Test
    void falhaAoSubirOAppDesfazNetworkEPostgresJaCriados() throws Exception {
        agentId = newAgentId();

        assertThatThrownBy(() -> provisioner.provision(
                new ProvisioningRequest(agentId, "tag-que-nao-existe-12345", "senha-de-teste", Map.of())))
                .isInstanceOf(BaileyProvisioningException.class);

        assertThat(containerExists("blobfish-agent-" + agentId + "-postgres")).isFalse();
        assertThat(networkExists("blobfish-agent-" + agentId)).isFalse();

        agentId = null; // provision falhou e ja desfez tudo, nada a limpar
    }

    @Test
    void montaOArquivoDeConfigDoAgenteViaVolume() throws Exception {
        agentId = newAgentId();

        Path hostConfigFile = tempDir.resolve("bot.yml");
        String yaml = BotConfigYaml.render(agentId, "Prompt de teste do volume.");
        Files.writeString(hostConfigFile, yaml);

        provisioner.provision(new ProvisioningRequest(
                agentId, "17-alpine", "senha-de-teste", appStandinEnv(),
                Map.of(hostConfigFile.toAbsolutePath().toString(), AgentConfigFileGenerator.CONTAINER_MOUNT_PATH)));

        String contentInsideContainer = docker("exec", "blobfish-agent-" + agentId + "-app",
                "cat", AgentConfigFileGenerator.CONTAINER_MOUNT_PATH);

        assertThat(contentInsideContainer).isEqualTo(yaml);
    }

    @Test
    void reconfiguraRecriaSoOContainerAppMantendoPostgresEAPorta() throws Exception {
        agentId = newAgentId();
        String postgresContainer = "blobfish-agent-" + agentId + "-postgres";
        String appContainer = "blobfish-agent-" + agentId + "-app";

        ProvisionedBaileyInstance original = provisioner.provision(
                new ProvisioningRequest(agentId, "17-alpine", "senha-de-teste", appStandinEnv()));

        String postgresContainerIdAntes = docker("inspect", "-f", "{{.Id}}", postgresContainer).trim();
        String appContainerIdAntes = docker("inspect", "-f", "{{.Id}}", appContainer).trim();

        Map<String, String> novoEnv = new java.util.HashMap<>(appStandinEnv());
        novoEnv.put("EVOLUTION_ENABLED", "true");
        ProvisionedBaileyInstance reconfigured = provisioner.reconfigure(
                new ProvisioningRequest(agentId, "17-alpine", "senha-de-teste", novoEnv));

        assertThat(reconfigured.appPort()).isEqualTo(original.appPort());
        assertThat(reconfigured.baseUrl()).isEqualTo(original.baseUrl());

        assertThat(docker("inspect", "-f", "{{.Id}}", postgresContainer).trim()).isEqualTo(postgresContainerIdAntes);
        assertThat(docker("inspect", "-f", "{{.Id}}", appContainer).trim()).isNotEqualTo(appContainerIdAntes);
        assertThat(isContainerRunning(postgresContainer)).isTrue();
        assertThat(isContainerRunning(appContainer)).isTrue();

        String appEnv = docker("inspect", "-f", "{{json .Config.Env}}", appContainer);
        assertThat(appEnv).contains("EVOLUTION_ENABLED=true");
    }

    @Test
    void reconfiguraPreservaEnvVarsAntigasNaoReinformadasENaoPrecisaDaDbPasswordDeNovo() throws Exception {
        agentId = newAgentId();
        String appContainer = "blobfish-agent-" + agentId + "-app";

        Map<String, String> envOriginal = new java.util.HashMap<>(appStandinEnv());
        envOriginal.put("ORIGINAL_MARKER", "mantenha-me");
        provisioner.provision(new ProvisioningRequest(agentId, "17-alpine", "senha-de-teste", envOriginal));

        // nem ORIGINAL_MARKER nem POSTGRES_PASSWORD/DB_PASSWORD sao
        // reinformados aqui - dbPassword() e so um valor qualquer,
        // ignorado pelo reconfigure (ver javadoc da interface).
        provisioner.reconfigure(new ProvisioningRequest(
                agentId, "17-alpine", "valor-irrelevante-ignorado", Map.of("EVOLUTION_ENABLED", "true")));

        String appEnv = docker("inspect", "-f", "{{json .Config.Env}}", appContainer);
        assertThat(appEnv).contains("ORIGINAL_MARKER=mantenha-me", "EVOLUTION_ENABLED=true", "DB_PASSWORD=senha-de-teste");
    }

    @Test
    void reconfigurarUmAgenteNuncaProvisionadoLancaExcecao() {
        agentId = newAgentId();

        assertThatThrownBy(() -> provisioner.reconfigure(
                new ProvisioningRequest(agentId, "17-alpine", "senha-de-teste", appStandinEnv())))
                .isInstanceOf(BaileyProvisioningException.class);

        agentId = null; // nada foi criado, nada a limpar
    }

    private static String newAgentId() {
        return "test-" + UUID.randomUUID();
    }

    private static Map<String, String> appStandinEnv() {
        return Map.of("POSTGRES_PASSWORD", "qualquer-coisa");
    }

    private static boolean isContainerRunning(String name) throws IOException, InterruptedException {
        return "true".equals(docker("inspect", "-f", "{{.State.Running}}", name).trim());
    }

    private static boolean containerExists(String name) throws IOException, InterruptedException {
        return dockerResult("inspect", name).exitCode() == 0;
    }

    private static boolean networkExists(String name) throws IOException, InterruptedException {
        return dockerResult("network", "inspect", name).exitCode() == 0;
    }

    private static String docker(String... args) throws IOException, InterruptedException {
        return dockerResult(args).output;
    }

    private static DockerResult dockerResult(String... args) throws IOException, InterruptedException {
        var command = new java.util.ArrayList<String>();
        command.add("docker");
        command.addAll(java.util.List.of(args));
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes());
        process.waitFor();
        return new DockerResult(process.exitValue(), output);
    }

    private record DockerResult(int exitCode, String output) {
    }
}
