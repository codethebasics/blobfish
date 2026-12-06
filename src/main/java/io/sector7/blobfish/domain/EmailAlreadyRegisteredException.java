package io.sector7.blobfish.domain;

/** Email ja usado por outro usuario - emails sao unicos globalmente, nao por tenant. */
public class EmailAlreadyRegisteredException extends RuntimeException {

    public EmailAlreadyRegisteredException(String message) {
        super(message);
    }
}
