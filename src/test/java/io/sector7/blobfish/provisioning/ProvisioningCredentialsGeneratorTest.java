package io.sector7.blobfish.provisioning;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProvisioningCredentialsGeneratorTest {

    private final ProvisioningCredentialsGenerator generator = new ProvisioningCredentialsGenerator();

    @Test
    void geraBootstrapApiKeyForteEDbPasswordENaoGuardaMaisNadaAlemDoNecessario() {
        ProvisioningCredentials credentials = generator.generate("chave-anthropic", "chave-openai");

        assertThat(credentials.bootstrapApiKey()).hasSize(64); // 32 bytes em hex
        assertThat(credentials.dbPassword()).isNotBlank();
        assertThat(credentials.appEnvironment()).containsExactlyInAnyOrderEntriesOf(java.util.Map.of(
                "BAILEY_SECURITY_BOOTSTRAP_API_KEY", credentials.bootstrapApiKey(),
                "ANTHROPIC_API_KEY", "chave-anthropic",
                "OPENAI_API_KEY", "chave-openai"));
    }

    @Test
    void duasChamadasGeramValoresDiferentes() {
        ProvisioningCredentials primeira = generator.generate("a", "b");
        ProvisioningCredentials segunda = generator.generate("a", "b");

        assertThat(primeira.bootstrapApiKey()).isNotEqualTo(segunda.bootstrapApiKey());
        assertThat(primeira.dbPassword()).isNotEqualTo(segunda.dbPassword());
    }

    @Test
    void semChaveAnthropicLancaMissingTenantAiKeysException() {
        assertThatThrownBy(() -> generator.generate(null, "chave-openai"))
                .isInstanceOf(MissingTenantAiKeysException.class);
        assertThatThrownBy(() -> generator.generate("  ", "chave-openai"))
                .isInstanceOf(MissingTenantAiKeysException.class);
    }

    @Test
    void semChaveOpenAiLancaMissingTenantAiKeysException() {
        assertThatThrownBy(() -> generator.generate("chave-anthropic", null))
                .isInstanceOf(MissingTenantAiKeysException.class);
        assertThatThrownBy(() -> generator.generate("chave-anthropic", ""))
                .isInstanceOf(MissingTenantAiKeysException.class);
    }
}
