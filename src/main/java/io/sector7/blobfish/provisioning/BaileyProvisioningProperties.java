package io.sector7.blobfish.provisioning;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * imageRepository e configuravel (nao so a tag) pra permitir trocar por
 * uma imagem leve nos testes - evita puxar a imagem real da Bailey
 * (~770MB) em todo "mvn verify". agentConfigDirectory e onde os
 * arquivos bot.yml por agente ficam no host antes de serem montados
 * por volume (AgentConfigFileGenerator) - precisa ser um caminho que o
 * daemon Docker consiga montar (em Docker Desktop, qualquer caminho
 * sob o perfil do usuario funciona sem configuracao extra).
 * defaultImageTag e a tag usada ao provisionar um agente novo (mesmo
 * default "develop" do docker-compose.yml da Bailey - "latest" ainda
 * nao existe, so passa a existir no primeiro marco tagueado dela).
 */
@ConfigurationProperties(prefix = "blobfish.provisioning")
public record BaileyProvisioningProperties(String imageRepository, String agentConfigDirectory, String defaultImageTag) {
}
