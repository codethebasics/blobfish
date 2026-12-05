package io.sector7.blobfish.bailey;

/** Falha de comunicacao com uma instancia Bailey que nao seja de autorizacao. */
public class BaileyIntegrationException extends RuntimeException {

    public BaileyIntegrationException(String message, Throwable cause) {
        super(message, cause);
    }
}
