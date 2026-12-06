package io.sector7.blobfish.controller;

import io.sector7.blobfish.bailey.BaileyIntegrationException;
import io.sector7.blobfish.bailey.BaileyUnauthorizedException;
import io.sector7.blobfish.bailey.InvalidWebhookSignatureException;
import io.sector7.blobfish.domain.AgentNotProvisionedException;
import io.sector7.blobfish.domain.EmailAlreadyRegisteredException;
import io.sector7.blobfish.domain.WhatsAppChannelAlreadyConnectedException;
import io.sector7.blobfish.evolution.EvolutionChannelAlreadyConnectedException;
import io.sector7.blobfish.evolution.EvolutionIntegrationException;
import io.sector7.blobfish.evolution.EvolutionPairingNotStartedException;
import io.sector7.blobfish.meta.MetaIntegrationException;
import io.sector7.blobfish.provisioning.BaileyProvisioningException;
import io.sector7.blobfish.provisioning.MissingTenantAiKeysException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.NoSuchElementException;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(BadCredentialsException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public void handleBadCredentials() {
    }

    @ExceptionHandler(NoSuchElementException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public void handleNotFound() {
    }

    @ExceptionHandler(InvalidWebhookSignatureException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public void handleInvalidWebhookSignature() {
    }

    @ExceptionHandler(BaileyUnauthorizedException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    public String handleBaileyUnauthorized(BaileyUnauthorizedException e) {
        return e.getMessage();
    }

    @ExceptionHandler(BaileyIntegrationException.class)
    @ResponseStatus(HttpStatus.BAD_GATEWAY)
    public String handleBaileyIntegration(BaileyIntegrationException e) {
        return e.getMessage();
    }

    @ExceptionHandler(MissingTenantAiKeysException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    public String handleMissingTenantAiKeys(MissingTenantAiKeysException e) {
        return e.getMessage();
    }

    @ExceptionHandler(BaileyProvisioningException.class)
    @ResponseStatus(HttpStatus.BAD_GATEWAY)
    public String handleBaileyProvisioning(BaileyProvisioningException e) {
        return e.getMessage();
    }

    @ExceptionHandler(AgentNotProvisionedException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    public String handleAgentNotProvisioned(AgentNotProvisionedException e) {
        return e.getMessage();
    }

    @ExceptionHandler(EvolutionChannelAlreadyConnectedException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public String handleEvolutionChannelAlreadyConnected(EvolutionChannelAlreadyConnectedException e) {
        return e.getMessage();
    }

    @ExceptionHandler(EvolutionIntegrationException.class)
    @ResponseStatus(HttpStatus.BAD_GATEWAY)
    public String handleEvolutionIntegration(EvolutionIntegrationException e) {
        return e.getMessage();
    }

    @ExceptionHandler(EvolutionPairingNotStartedException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    public String handleEvolutionPairingNotStarted(EvolutionPairingNotStartedException e) {
        return e.getMessage();
    }

    @ExceptionHandler(EmailAlreadyRegisteredException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public String handleEmailAlreadyRegistered(EmailAlreadyRegisteredException e) {
        return e.getMessage();
    }

    @ExceptionHandler(WhatsAppChannelAlreadyConnectedException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public String handleWhatsAppChannelAlreadyConnected(WhatsAppChannelAlreadyConnectedException e) {
        return e.getMessage();
    }

    @ExceptionHandler(MetaIntegrationException.class)
    @ResponseStatus(HttpStatus.BAD_GATEWAY)
    public String handleMetaIntegration(MetaIntegrationException e) {
        return e.getMessage();
    }
}
