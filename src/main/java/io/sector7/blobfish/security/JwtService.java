package io.sector7.blobfish.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.sector7.blobfish.domain.Role;
import io.sector7.blobfish.domain.TenantId;
import io.sector7.blobfish.domain.UserId;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

@Service
public class JwtService {

    private static final String CLAIM_TENANT_ID = "tenant_id";
    private static final String CLAIM_ROLE = "role";

    private final SecretKey key;
    private final BlobfishSecurityProperties properties;

    public JwtService(BlobfishSecurityProperties properties) {
        this.properties = properties;
        this.key = Keys.hmacShaKeyFor(properties.jwtSecret().getBytes(StandardCharsets.UTF_8));
    }

    public String issue(UserId userId, TenantId tenantId, Role role) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(userId.value().toString())
                .claim(CLAIM_TENANT_ID, tenantId.value().toString())
                .claim(CLAIM_ROLE, role.name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(properties.jwtTtl())))
                .signWith(key)
                .compact();
    }

    public AuthenticatedPrincipal parse(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        return new AuthenticatedPrincipal(
                UserId.of(claims.getSubject()),
                TenantId.of(claims.get(CLAIM_TENANT_ID, String.class)),
                Role.valueOf(claims.get(CLAIM_ROLE, String.class)));
    }
}
