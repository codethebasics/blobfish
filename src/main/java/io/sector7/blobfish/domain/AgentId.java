package io.sector7.blobfish.domain;

import java.util.Objects;
import java.util.UUID;

public record AgentId(UUID value) {

    public AgentId {
        Objects.requireNonNull(value, "value");
    }

    public static AgentId newId() {
        return new AgentId(UUID.randomUUID());
    }

    public static AgentId of(String value) {
        return new AgentId(UUID.fromString(value));
    }
}
