package io.sector7.blobfish.evolution;

/**
 * Fala com o servidor Evolution compartilhado do Blobfish (ADR 0002 -
 * um servidor so, N "instance", uma por agente) via HTTP. Implementacao
 * real via RestClient; fake nos testes, mesmo padrao de BaileyClient.
 */
public interface EvolutionClient {

    /** POST /instance/create - integration fixo "WHATSAPP-BAILEYS", qrcode=true. */
    EvolutionInstance createInstance(String instanceName);

    /** GET /instance/connectionState/{instanceName}. */
    EvolutionConnectionState connectionState(String instanceName);

    /**
     * DELETE /instance/delete/{instanceName} - idempotente do lado de
     * quem chama: implementacoes devolvem normalmente mesmo se a
     * Evolution responder 404 (instance ja removida antes).
     */
    void deleteInstance(String instanceName);
}
