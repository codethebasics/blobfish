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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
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
    private static final Pattern IP_ADDRESS_IN_NETWORK_SETTINGS = Pattern.compile("\"IPAddress\":\"([^\"]+)\"");
    private static final Pattern HOST_PORT_IN_PORT_BINDINGS = Pattern.compile("\"HostPort\":\"(\\d+)\"");
    private static final Pattern ENV_ENTRY = Pattern.compile("\"([^\"=]+)=([^\"]*)\"");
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
            String postgresIp = resolveContainerIp(postgresContainer);
            startApp(appContainer, networkName, appPort, postgresIp, request);
        } catch (RuntimeException e) {
            log.warn("Provisionamento do agente {} falhou, desfazendo recursos ja criados", request.agentId(), e);
            deprovision(request.agentId());
            throw e;
        }

        return new ProvisionedBaileyInstance(request.agentId(), "http://localhost:" + appPort, appPort, dbPort, networkName);
    }

    /**
     * request.dbPassword() NAO e usado aqui (so por provision()) - o
     * postgres nao e recriado, a senha dele nao muda, e o valor certo
     * ja esta no env do container app antigo (DB_PASSWORD), lido de
     * volta via resolveContainerEnv em vez de exigir que quem chama
     * lembre esse segredo (contraria o motivo de ProvisioningCredentials
     * nao persistir isso). Pelo mesmo motivo, request.appEnvironment()
     * e so o que muda - o resto do env antigo (ANTHROPIC_API_KEY,
     * OPENAI_API_KEY, BAILEY_SECURITY_BOOTSTRAP_API_KEY etc.) e
     * recuperado do container antigo antes de derruba-lo e mesclado
     * (request tem prioridade pra chaves repetidas). volumeMounts()
     * NAO e mesclado - quem chama precisa re-informar qualquer volume
     * que ainda faca sentido (o path do bot.yml e deterministico a
     * partir do agentId, facil de recalcular).
     */
    @Override
    public ProvisionedBaileyInstance reconfigure(ProvisioningRequest request) {
        if (!VALID_AGENT_ID.matcher(request.agentId()).matches()) {
            throw new BaileyProvisioningException("agentId invalido pra nome de container Docker: " + request.agentId());
        }

        String networkName = networkName(request.agentId());
        String postgresContainer = postgresContainerName(request.agentId());
        String appContainer = appContainerName(request.agentId());

        String postgresIp = resolveContainerIp(postgresContainer);
        int dbPort = resolveHostPort(postgresContainer);
        int appPort = resolveHostPort(appContainer);

        Map<String, String> existingEnv = resolveContainerEnv(appContainer);
        String dbPassword = existingEnv.get("DB_PASSWORD");
        if (dbPassword == null) {
            throw new BaileyProvisioningException(
                    "Container " + appContainer + " nao tinha DB_PASSWORD no ambiente - nao e seguro reconfigurar");
        }

        Map<String, String> mergedEnv = new LinkedHashMap<>(existingEnv);
        mergedEnv.remove("DB_URL");
        mergedEnv.remove("DB_USERNAME");
        mergedEnv.remove("DB_PASSWORD");
        mergedEnv.putAll(request.appEnvironment());

        ProvisioningRequest mergedRequest = new ProvisioningRequest(
                request.agentId(), request.imageTag(), dbPassword, mergedEnv, request.volumeMounts());

        run("rm", "-f", appContainer);
        startApp(appContainer, networkName, appPort, postgresIp, mergedRequest);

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

    /**
     * O IP e resolvido na mao (docker inspect) em vez de usar o nome do
     * container via o DNS embutido do Docker na network - essa maquina
     * de dev mostrou o DNS embutido falhando silenciosamente (Docker
     * Desktop + WSL2, "Message too long" no resolver 127.0.0.11, bug
     * conhecido de MTU) o que deixava o app sem conseguir resolver o
     * hostname do postgres. IP direto nao depende dessa camada.
     *
     * {{json .NetworkSettings.Networks}} em vez de indexar pelo nome
     * da network dentro do template (`{{(index ... "nome")}}`) -
     * aspas duplas embutidas num unico argumento do ProcessBuilder nao
     * sobrevivem a reconstrucao da linha de comando no Windows
     * (CreateProcess tem suas proprias regras de escaping, diferentes
     * das do parser de template do Go) - sem aspas, sem esse problema.
     * O container so esta numa network, entao basta o primeiro IP do
     * JSON devolvido.
     */
    private String resolveContainerIp(String containerName) {
        DockerCommandResult result = run("inspect", "-f", "{{json .NetworkSettings.Networks}}", containerName);
        var matcher = IP_ADDRESS_IN_NETWORK_SETTINGS.matcher(result.output());
        if (!matcher.find()) {
            throw new BaileyProvisioningException(
                    "Nao foi possivel resolver o IP do container " + containerName + " a partir de: " + result.output());
        }
        return matcher.group(1);
    }

    /**
     * Mesmo motivo de resolveContainerIp pra evitar aspas num unico
     * argumento do ProcessBuilder - {{json .NetworkSettings.Ports}}
     * em vez de indexar "8080/tcp" dentro do template. O container so
     * expoe uma porta, entao basta o primeiro HostPort do JSON.
     */
    private int resolveHostPort(String containerName) {
        DockerCommandResult result = run("inspect", "-f", "{{json .NetworkSettings.Ports}}", containerName);
        var matcher = HOST_PORT_IN_PORT_BINDINGS.matcher(result.output());
        if (!matcher.find()) {
            throw new BaileyProvisioningException(
                    "Nao foi possivel resolver a porta do host do container " + containerName + " a partir de: " + result.output());
        }
        return Integer.parseInt(matcher.group(1));
    }

    /**
     * {{json .Config.Env}} devolve um array JSON de "CHAVE=valor" -
     * mesmo motivo de evitar aspas indexando campo dentro do template
     * (so que aqui nao tem indexacao nenhuma, so parse do array).
     * Valor pode conter "=" (base64, URL com query string) - o regex
     * so exclui "=" da CHAVE, nunca do valor.
     */
    private Map<String, String> resolveContainerEnv(String containerName) {
        DockerCommandResult result = run("inspect", "-f", "{{json .Config.Env}}", containerName);
        Map<String, String> env = new LinkedHashMap<>();
        Matcher matcher = ENV_ENTRY.matcher(result.output());
        while (matcher.find()) {
            env.put(matcher.group(1), matcher.group(2));
        }
        return env;
    }

    private void startApp(String containerName, String networkName, int appPort, String postgresIp, ProvisioningRequest request) {
        List<String> command = new ArrayList<>(List.of(
                "run", "-d", "--name", containerName, "--network", networkName,
                "-e", "DB_URL=jdbc:postgresql://" + postgresIp + ":5432/bailey",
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

    private DockerCommandResult run(String... args) {
        DockerCommandResult result = tryRun(args);
        if (result.exitCode() != 0) {
            throw new BaileyProvisioningException(
                    "Comando 'docker " + String.join(" ", args) + "' falhou (exit " + result.exitCode() + "): " + result.output());
        }
        return result;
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
