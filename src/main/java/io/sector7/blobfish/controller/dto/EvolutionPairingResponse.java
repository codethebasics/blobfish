package io.sector7.blobfish.controller.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.sector7.blobfish.evolution.EvolutionInstance;

/**
 * So os dois campos que o painel precisa pra mostrar o QR - nunca a
 * api key da instance (EvolutionInstance.apiKey(), fica so no banco).
 */
public record EvolutionPairingResponse(
        @JsonProperty("instance_name") String instanceName,
        @JsonProperty("qr_code_base64") String qrCodeBase64) {

    public static EvolutionPairingResponse from(EvolutionInstance instance) {
        return new EvolutionPairingResponse(instance.instanceName(), instance.qrCodeBase64());
    }
}
