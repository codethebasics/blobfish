package io.sector7.blobfish.provisioning;

/**
 * Renderiza so o fragmento `bailey.bot` (ARCHITECTURE.md M2) que a
 * Bailey consome via `spring.config.additional-location` (M6 dela,
 * `PROVISIONING_RUNBOOK.md`) - nao usa nenhuma lib de YAML: a forma e
 * fixa e pequena (duas chaves, um texto livre), e um emissor de
 * proposito geral arriscaria mais do que ajudaria aqui. `system-prompt`
 * vai como bloco literal (`|`) - igual ao `application.yml` default da
 * Bailey - pra nao precisar escapar nada do texto do prompt; `id` vai
 * entre aspas duplas (com escaping) por seguranca, mesmo sabendo que
 * quem chama ja valida o formato em outro lugar (DockerCliBaileyProvisioner).
 */
public final class BotConfigYaml {

    private BotConfigYaml() {
    }

    public static String render(String botId, String systemPrompt) {
        StringBuilder yaml = new StringBuilder();
        yaml.append("bailey:\n");
        yaml.append("  bot:\n");
        yaml.append("    id: \"").append(escapeDoubleQuoted(botId)).append("\"\n");
        yaml.append("    system-prompt: |\n");
        for (String line : systemPrompt.split("\n", -1)) {
            yaml.append("      ").append(line).append('\n');
        }
        return yaml.toString();
    }

    private static String escapeDoubleQuoted(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
