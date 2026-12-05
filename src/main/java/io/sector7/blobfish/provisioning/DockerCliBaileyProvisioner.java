package io.sector7.blobfish.provisioning;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Orquestra via o binario `docker` (subprocess), nao uma lib Java tipo
 * docker-java - esta maquina de dev ja mostrou incompatibilidade entre
 * clientes Docker Java antigos e o Docker Desktop atual (ver memoria de
 * ambiente), enquanto o CLI em si funciona sem configuracao extra.
 * Postgres e pgvector/pgvector:pg17, mesma imagem do docker-compose.yml
 * da Bailey (ela precisa da extensao vector pra embeddings da KB).
 */
@Component
public class DockerCliBaileyProvisioner implements BaileyProvisioner {

    private static final Logger log = LoggerFactory.getLogger(DockerCliBaileyProvisioner.class);

    private static final Pattern VALID_AGENT_ID = Pattern.compile("[a-zA-Z0-9][a-zA-Z0-9_.-]+");
    private static final String POSTGRES_IMAGE = "pgvector/pgvector:pg17";
    private static final Duration COMMAND_TIMEOUT = Duration.ofSeconds(60);
    private static final Duration POSTGRES_READY_TIMEOUT = Duration.ofSeconds(30);

    private final BaileyProvisioningProperties properties;

    public DockerCliBaileyProvisioner(BaileyProvisioningProperties properties) {
        this.properties = properties;
    }

    @Override
    public ProvisionedBaileyInstance provision(ProvisioningRequest request) {
        if (!VALID_AGENT_ID.matcher(request.agentId()).matches()) {
            throw new BaileyProvisioningException("agentId invalido pra nome de container Docker: " + request.agentId());
        }

        String networkName = networkName(request.agentId());
        String postgresContainer = postgresContainerName(request.agentId());
        String appContainer = appContainerName(request.agentId());

        int dbPort = findFreePort();
        int appPort = findFreePort(dbPort);

        try {
            run("network", "create", networkName);
            startPostgres(postgresContainer, networkName, dbPort, request.dbPassword());
            waitForPostgresReady(postgresContainer);
            startApp(appContainer, networkName, appPort, postgresContainer, request);
        } catch (RuntimeException e) {
            log.warn("Provisionamento do agente {} falhou, desfazendo recursos ja criados", request.agentId(), e);
            deprovision(request.agentId());
            throw e;
        }

        return new ProvisionedBaileyInstance(request.agentId(), "http://localhost:" + appPort, appPort, dbPort, networkName);
    }

    @Override
    public void deprovision(String agentId) {
        runIgnoringFailure("rm", "-f", appContainerName(agentId));
        runIgnoringFailure("rm", "-f", postgresContainerName(agentId));
        runIgnoringFailure("network", "rm", networkName(agentId));
    }

    private void startPostgres(String containerName, String networkName, int dbPort, String dbPassword) {
        run("run", "-d", "--name", containerName, "--network", networkName,
                "-e", "POSTGRES_DB=bailey",
                "-e", "POSTGRES_USER=bailey",
                "-e", "POSTGRES_PASSWORD=" + dbPassword,
                "-p", dbPort + ":5432",
                POSTGRES_IMAGE);
    }

    private void waitForPostgresReady(String containerName) {
        Instant deadline = Instant.now().plus(POSTGRES_READY_TIMEOUT);
        while (Instant.now().isBefore(deadline)) {
            if (tryRun("exec", containerName, "pg_isready", "-U", "bailey").exitCode() == 0) {
                return;
            }
            sleep(Duration.ofSeconds(1));
        }
        throw new BaileyProvisioningException(
                "Postgres do container " + containerName + " nao ficou pronto em " + POSTGRES_READY_TIMEOUT.getSeconds() + "s");
    }

    private void startApp(String containerName, String networkName, int appPort, String postgresContainer, ProvisioningRequest request) {
        List<String> command = new ArrayList<>(List.of(
                "run", "-d", "--name", containerName, "--network", networkName,
                "-e", "DB_URL=jdbc:postgresql://" + postgresContainer + ":5432/bailey",
                "-e", "DB_USERNAME=bailey",
                "-e", "DB_PASSWORD=" + request.dbPassword()));

        for (Map.Entry<String, String> entry : request.appEnvironment().entrySet()) {
            command.add("-e");
            command.add(entry.getKey() + "=" + entry.getValue());
        }

        for (Map.Entry<String, String> entry : request.volumeMounts().entrySet()) {
            command.add("-v");
            command.add(entry.getKey() + ":" + entry.getValue() + ":ro");
        }

        command.add("-p");
        command.add(appPort + ":8080");
        command.add(properties.imageRepository() + ":" + request.imageTag());

        run(command.toArray(String[]::new));
    }

    private static String networkName(String agentId) {
        return "blobfish-agent-" + agentId;
    }

    private static String postgresContainerName(String agentId) {
        return "blobfish-agent-" + agentId + "-postgres";
    }

    private static String appContainerName(String agentId) {
        return "blobfish-agent-" + agentId + "-app";
    }

    private static int findFreePort(int... avoid) {
        for (int attempt = 0; attempt < 10; attempt++) {
            try (ServerSocket socket = new ServerSocket(0)) {
                int port = socket.getLocalPort();
                boolean clashes = false;
                for (int taken : avoid) {
                    if (taken == port) {
                        clashes = true;
                        break;
                    }
                }
                if (!clashes) {
                    return port;
                }
            } catch (IOException e) {
                throw new BaileyProvisioningException("Falha ao alocar porta livre no host", e);
            }
        }
        throw new BaileyProvisioningException("Nao foi possivel alocar uma porta livre distinta apos 10 tentativas");
    }

    private void run(String... args) {
        DockerCommandResult result = tryRun(args);
        if (result.exitCode() != 0) {
            throw new BaileyProvisioningException(
                    "Comando 'docker " + String.join(" ", args) + "' falhou (exit " + result.exitCode() + "): " + result.output());
        }
    }

    private void runIgnoringFailure(String... args) {
        DockerCommandResult result = tryRun(args);
        if (result.exitCode() != 0) {
            log.debug("Comando 'docker {}' terminou com exit {} (ignorado, provavelmente recurso ja nao existia): {}",
                    String.join(" ", args), result.exitCode(), result.output());
        }
    }

    private DockerCommandResult tryRun(String... args) {
        List<String> command = new ArrayList<>();
        command.add("docker");
        command.addAll(List.of(args));

        try {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            boolean finished = process.waitFor(COMMAND_TIMEOUT.getSeconds(), TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                throw new BaileyProvisioningException("Comando 'docker " + String.join(" ", args) + "' excedeu o timeout de "
                        + COMMAND_TIMEOUT.getSeconds() + "s");
            }
            return new DockerCommandResult(process.exitValue(), output);
        } catch (IOException e) {
            throw new BaileyProvisioningException("Falha ao executar 'docker " + String.join(" ", args) + "'", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BaileyProvisioningException("Interrompido executando 'docker " + String.join(" ", args) + "'", e);
        }
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BaileyProvisioningException("Interrompido esperando o Postgres ficar pronto", e);
        }
    }

    private record DockerCommandResult(int exitCode, String output) {
    }
}
