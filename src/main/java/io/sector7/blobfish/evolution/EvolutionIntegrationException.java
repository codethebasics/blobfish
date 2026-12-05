package io.sector7.blobfish.evolution;

/** Falha de comunicacao com o servidor Evolution compartilhado. */
public class EvolutionIntegrationException extends RuntimeException {

    public EvolutionIntegrationException(String message, Throwable cause) {
        super(message, cause);
    }
}
