package io.sector7.blobfish.repository;

import io.sector7.blobfish.domain.Agent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AgentRepository extends JpaRepository<Agent, UUID> {

    List<Agent> findAllByTenantId(UUID tenantId);

    Optional<Agent> findByIdAndTenantId(UUID id, UUID tenantId);
}
