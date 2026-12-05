package io.sector7.blobfish.provisioning;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BotConfigYamlTest {

    @Test
    void rendeizaIdEntreAspasESystemPromptComoBlocoLiteral() {
        String yaml = BotConfigYaml.render("agente-123", "Seja cordial.");

        assertThat(yaml).isEqualTo("""
                bailey:
                  bot:
                    id: "agente-123"
                    system-prompt: |
                      Seja cordial.
                """);
    }

    @Test
    void systemPromptMultilinhaPreservaCadaLinhaIndentada() {
        String yaml = BotConfigYaml.render("agente-123", "Linha 1.\nLinha 2.");

        assertThat(yaml).isEqualTo("""
                bailey:
                  bot:
                    id: "agente-123"
                    system-prompt: |
                      Linha 1.
                      Linha 2.
                """);
    }

    @Test
    void systemPromptComCaracteresEspeciaisDeYamlNaoPrecisaDeEscape() {
        String prompt = "Responda: \"ola\" - use o formato {chave: valor} e # nao e comentario aqui.";

        String yaml = BotConfigYaml.render("agente-123", prompt);

        assertThat(yaml).contains("      " + prompt);
    }

    @Test
    void idComAspasDuplasEBarraInvertidaEEscapado() {
        String yaml = BotConfigYaml.render("agente \"estranho\" \\ nome", "prompt");

        assertThat(yaml).contains("id: \"agente \\\"estranho\\\" \\\\ nome\"");
    }
}
