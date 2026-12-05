package io.sector7.blobfish.provisioning;

import java.util.Map;

/**
 * bootstrapApiKey vira a api_key_bailey do Agent (cifrada em repouso,
 * item futuro "POST /v1/agents ganha modo provisionar") - e o unico
 * valor aqui que o Blobfish precisa lembrar depois. dbPassword e
 * appEnvironment sao so pra esta chamada de provisionamento; nenhum
 * dos dois precisa ficar guardado em lugar nenhum depois que os
 * containers sobem.
 */
public record ProvisioningCredentials(String bootstrapApiKey, String dbPassword, Map<String, String> appEnvironment) {
}
