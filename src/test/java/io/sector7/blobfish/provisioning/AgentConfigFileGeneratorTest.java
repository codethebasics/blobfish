package io.sector7.blobfish.provisioning;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class AgentConfigFileGeneratorTest {

    @TempDir
    Path tempDir;

    @Test
    void escreveOArquivoComOPromptInformado() throws IOException {
        var generator = new AgentConfigFileGenerator(new BaileyProvisioningProperties("qualquer", tempDir.toString(), "qualquer"));

        Path file = generator.write("agente-1", "agente-1", "Recepcao", "Atenda com cuidado.");

        assertThat(file).exists();
        assertThat(Files.readString(file)).isEqualTo(BotConfigYaml.render("agente-1", "Atenda com cuidado."));
    }

    @Test
    void usaPromptMinimoPadraoQuandoNaoInformado() throws IOException {
        var generator = new AgentConfigFileGenerator(new BaileyProvisioningProperties("qualquer", tempDir.toString(), "qualquer"));

        Path file = generator.write("agente-2", "agente-2", "Recepcao", null);

        assertThat(Files.readString(file))
                .isEqualTo(BotConfigYaml.render("agente-2", "Você atende clientes do agente Recepcao. Seja cordial e objetivo."));
    }

    @Test
    void doisAgentesGeramArquivosSeparados() throws IOException {
        var generator = new AgentConfigFileGenerator(new BaileyProvisioningProperties("qualquer", tempDir.toString(), "qualquer"));

        Path file1 = generator.write("agente-a", "agente-a", "A", "prompt a");
        Path file2 = generator.write("agente-b", "agente-b", "B", "prompt b");

        assertThat(file1).isNotEqualTo(file2);
        assertThat(Files.readString(file1)).contains("prompt a");
        assertThat(Files.readString(file2)).contains("prompt b");
    }
}
