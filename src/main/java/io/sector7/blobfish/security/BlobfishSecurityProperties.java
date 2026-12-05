package io.sector7.blobfish.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "blobfish.security")
public record BlobfishSecurityProperties(String jwtSecret, Duration jwtTtl, String encryptionKey) {
}
