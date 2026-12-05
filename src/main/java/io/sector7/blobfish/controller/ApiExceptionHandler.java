package io.sector7.blobfish.controller;

import io.sector7.blobfish.bailey.BaileyIntegrationException;
import io.sector7.blobfish.bailey.BaileyUnauthorizedException;
import io.sector7.blobfish.bailey.InvalidWebhookSignatureException;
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
}
