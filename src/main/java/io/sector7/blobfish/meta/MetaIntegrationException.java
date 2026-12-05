package io.sector7.blobfish.meta;

/** Falha de comunicacao com a Graph API da Meta. */
public class MetaIntegrationException extends RuntimeException {

    public MetaIntegrationException(String message, Throwable cause) {
        super(message, cause);
    }
}
