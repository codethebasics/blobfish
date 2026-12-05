package io.sector7.blobfish.security;

import io.sector7.blobfish.domain.Role;
import io.sector7.blobfish.domain.TenantId;
import io.sector7.blobfish.domain.UserId;

public record AuthenticatedPrincipal(UserId userId, TenantId tenantId, Role role) {
}
