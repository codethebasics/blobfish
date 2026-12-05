package io.sector7.blobfish.provisioning;

import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Escreve o fragmento `bailey.bot` (ver {@link BotConfigYaml}) num
 * arquivo no host, pronto pra ser montado por volume num container
 * (DockerCliBaileyProvisioner.ProvisioningRequest#volumeMounts) -
 * caminho dentro do container sempre `/config/bot.yml`, mesma
 * convencao documentada em `bailey/docker/docker-compose.yml`.
 */
@Component
public class AgentConfigFileGenerator {

    public static final String CONTAINER_MOUNT_PATH = "/config/bot.yml";

    private final BaileyProvisioningProperties properties;

    public AgentConfigFileGenerator(BaileyProvisioningProperties properties) {
        this.properties = properties;
    }

    /**
     * botId vira `bailey.bot.id` - o Blobfish usa o proprio agentId (a
     * Bailey nunca le esse valor de volta, so precisa dele como ancora
     * de integridade referencial na tabela bots, ver BotBootstrap).
     * systemPrompt em branco/nulo cai num texto minimo generico com o
     * nome do agente.
     */
    public Path write(String agentId, String botId, String agentName, String systemPrompt) {
        String effectivePrompt = (systemPrompt == null || systemPrompt.isBlank())
                ? defaultSystemPrompt(agentName)
                : systemPrompt;

        String yaml = BotConfigYaml.render(botId, effectivePrompt);

        try {
            Path file = resolvePath(agentId);
            Files.createDirectories(file.getParent());
            Files.writeString(file, yaml, StandardCharsets.UTF_8);
            return file;
        } catch (IOException e) {
            throw new BaileyProvisioningException("Falha ao escrever o config do agente " + agentId, e);
        }
    }

    /**
     * Mesmo caminho que write() usa, sem escrever nada - pra quem
     * precisa re-montar o volume num reconfigure()
     * (BaileyProvisioner#reconfigure) sem regerar o conteudo do
     * arquivo (ele nao muda so por ligar um canal).
     */
    public Path resolvePath(String agentId) {
        return Path.of(properties.agentConfigDirectory()).resolve(agentId).resolve("bot.yml");
    }

    private static String defaultSystemPrompt(String agentName) {
        return "Você atende clientes do agente " + agentName + ". Seja cordial e objetivo.";
    }
}
