package io.sector7.blobfish.controller.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Cadastro self-service (sem controle de abuso de proposito - sem
 * billing/verificacao ainda, AGENTS.md "nao antecipar"): cria um
 * Tenant novo e o primeiro User dele (Role.OPERATOR).
 */
public record RegisterRequest(
        @NotBlank @JsonProperty("tenant_name") String tenantName,
        @Email @NotBlank String email,
        @NotBlank @Size(min = 8) String password) {
}
