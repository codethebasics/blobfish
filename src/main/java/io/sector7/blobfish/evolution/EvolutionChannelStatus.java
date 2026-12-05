package io.sector7.blobfish.evolution;

/** Resultado de uma consulta de status de pareamento (EvolutionChannelService#checkPairingStatus). */
public record EvolutionChannelStatus(EvolutionConnectionState connectionState, boolean channelEnabled) {
}
