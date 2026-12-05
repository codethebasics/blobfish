package io.sector7.blobfish.domain;

/**
 * Unico papel que existe em M1 (operador do cliente, dono do Tenant).
 * Administracao entre tenants fica pra quando houver caso real
 * (ARCHITECTURE.md secao 3) - nao antecipar.
 */
public enum Role {
    OPERATOR
}
