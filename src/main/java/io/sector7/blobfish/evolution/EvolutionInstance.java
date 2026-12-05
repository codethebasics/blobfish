package io.sector7.blobfish.evolution;

/**
 * apiKey e o "hash" devolvido pela Evolution na criacao - o token
 * especifico dessa instance (diferente da global-api-key do servidor).
 * qrCodeBase64 ja vem no formato "data:image/png;base64,..." pronto
 * pro frontend mostrar direto num <img>.
 */
public record EvolutionInstance(String instanceName, String instanceId, String apiKey, String qrCodeBase64) {
}
