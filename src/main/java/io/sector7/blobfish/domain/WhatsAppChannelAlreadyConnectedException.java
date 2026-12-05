package io.sector7.blobfish.domain;

/** O agente ja tem um numero WhatsApp Cloud conectado - evita sobrescrever/orfanizar a credencial atual. */
public class WhatsAppChannelAlreadyConnectedException extends RuntimeException {

    public WhatsAppChannelAlreadyConnectedException(String message) {
        super(message);
    }
}
