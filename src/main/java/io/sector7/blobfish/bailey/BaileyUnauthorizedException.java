package io.sector7.blobfish.bailey;

/** api_key_bailey sem o escopo events:manage (ou invalida) - ARCHITECTURE.md secao 4. */
public class BaileyUnauthorizedException extends RuntimeException {

    public BaileyUnauthorizedException(String message) {
        super(message);
    }
}
