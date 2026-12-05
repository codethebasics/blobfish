package io.sector7.blobfish.repository;

import io.sector7.blobfish.domain.Agent;
import io.sector7.blobfish.domain.AgentId;
import io.sector7.blobfish.domain.AgentStatus;
import io.sector7.blobfish.domain.Tenant;
import io.sector7.blobfish.domain.TenantId;
import io.sector7.blobfish.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class AgentRepositoryTest extends AbstractIntegrationTest {

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private AgentRepository agentRepository;

    @Test
    void credencialDoCanalEvolutionSobreviveAoRoundTripCifrada() {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        Agent agent = new Agent(AgentId.newId(), tenant.id(), "Recepcao", "https://bailey.com",
                "chave-bailey", "segredo-webhook", AgentStatus.CONNECTED);

        assertThat(agent.evolutionInstanceName()).isNull();
        assertThat(agent.evolutionApiKey()).isNull();

        agent.connectEvolutionChannel("agente-instance", "hash-da-evolution");
        agentRepository.save(agent);
        agentRepository.flush();

        Agent reloaded = agentRepository.findById(agent.id().value()).orElseThrow();

        assertThat(reloaded.evolutionInstanceName()).isEqualTo("agente-instance");
        assertThat(reloaded.evolutionApiKey()).isEqualTo("hash-da-evolution");
    }

    @Test
    void agenteSemCanalEvolutionTemCamposNulos() {
        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), "Clinica Sorriso"));
        Agent agent = new Agent(AgentId.newId(), tenant.id(), "Recepcao", "https://bailey.com",
                "chave-bailey", "segredo-webhook", AgentStatus.CONNECTED);
        agentRepository.save(agent);
        agentRepository.flush();

        Agent reloaded = agentRepository.findById(agent.id().value()).orElseThrow();

        assertThat(reloaded.evolutionInstanceName()).isNull();
        assertThat(reloaded.evolutionApiKey()).isNull();
    }
}
