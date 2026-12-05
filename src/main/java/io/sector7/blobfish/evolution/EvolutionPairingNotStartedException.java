package io.sector7.blobfish.evolution;

/** Consulta de status de pareamento antes do POST ter criado a instance (Agent.evolutionInstanceName == null). */
public class EvolutionPairingNotStartedException extends RuntimeException {

    public EvolutionPairingNotStartedException(String message) {
        super(message);
    }
}
