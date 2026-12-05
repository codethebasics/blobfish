package io.sector7.blobfish.evolution;

/** O agente ja tem uma instance Evolution criada - evita duplicar/orfanizar instances na Evolution. */
public class EvolutionChannelAlreadyConnectedException extends RuntimeException {

    public EvolutionChannelAlreadyConnectedException(String message) {
        super(message);
    }
}
