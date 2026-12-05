package io.sector7.blobfish.provisioning;

/** baseUrl ja e o valor pronto pra salvar em Agent.baseUrl (item futuro do M2). */
public record ProvisionedBaileyInstance(String agentId, String baseUrl, int appPort, int dbPort, String networkName) {
}
