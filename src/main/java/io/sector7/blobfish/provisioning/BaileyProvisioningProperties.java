package io.sector7.blobfish.provisioning;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * imageRepository e configuravel (nao so a tag) pra permitir trocar por
 * uma imagem leve nos testes - evita puxar a imagem real da Bailey
 * (~770MB) em todo "mvn verify".
 */
@ConfigurationProperties(prefix = "blobfish.provisioning")
public record BaileyProvisioningProperties(String imageRepository) {
}
