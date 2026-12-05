package io.sector7.blobfish.controller.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;

/**
 * Corpo enviado pelo frontend ao fim do fluxo de Embedded Signup do
 * SDK JS da Meta. `code` vem do callback de autenticação (TTL de 5
 * minutos - ver MetaGraphClient); `phone_number_id`/`waba_id` vêm
 * direto do evento `WA_EMBEDDED_SIGNUP` do SDK - o Blobfish não os
 * descobre via Graph API (ver nota em MetaGraphClient).
 */
public record WhatsAppEmbeddedSignupRequest(
        @NotBlank String code,
        @NotBlank @JsonProperty("phone_number_id") String phoneNumberId,
        @NotBlank @JsonProperty("waba_id") String wabaId) {
}
