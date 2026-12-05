package io.sector7.blobfish.security;

import org.springframework.security.core.context.SecurityContextHolder;

/** Unica fonte do tenant/usuario logado - nunca ler de parametro de request. */
public final class CurrentPrincipal {

    private CurrentPrincipal() {
    }

    public static AuthenticatedPrincipal get() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (!(principal instanceof AuthenticatedPrincipal authenticatedPrincipal)) {
            throw new IllegalStateException("Nenhum usuario autenticado no contexto atual");
        }
        return authenticatedPrincipal;
    }
}
