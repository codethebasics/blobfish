package io.sector7.blobfish.support;

import io.sector7.blobfish.evolution.EvolutionClient;
import io.sector7.blobfish.evolution.EvolutionConnectionState;
import io.sector7.blobfish.evolution.EvolutionInstance;
import io.sector7.blobfish.evolution.EvolutionIntegrationException;

import java.util.ArrayList;
import java.util.List;

/** Fake do EvolutionClient - nenhum teste de orquestracao chama uma Evolution de verdade. */
public class FakeEvolutionClient implements EvolutionClient {

    private final List<String> createInstanceCalls = new ArrayList<>();
    private final List<String> connectionStateCalls = new ArrayList<>();
    private final List<String> deleteInstanceCalls = new ArrayList<>();
    private EvolutionConnectionState nextConnectionState = EvolutionConnectionState.CONNECTING;
    private boolean rejectNextCreate = false;
    private boolean rejectNextDelete = false;

    @Override
    public EvolutionInstance createInstance(String instanceName) {
        createInstanceCalls.add(instanceName);
        if (rejectNextCreate) {
            rejectNextCreate = false;
            throw new EvolutionIntegrationException("Falha simulada ao criar a instance", null);
        }
        return new EvolutionInstance(instanceName, "fake-instance-id", "fake-hash-" + createInstanceCalls.size(),
                "data:image/png;base64,fake-qr-code");
    }

    @Override
    public EvolutionConnectionState connectionState(String instanceName) {
        connectionStateCalls.add(instanceName);
        return nextConnectionState;
    }

    @Override
    public void deleteInstance(String instanceName) {
        deleteInstanceCalls.add(instanceName);
        if (rejectNextDelete) {
            rejectNextDelete = false;
            throw new EvolutionIntegrationException("Falha simulada ao remover a instance", null);
        }
    }

    public void rejectNextCreate() {
        this.rejectNextCreate = true;
    }

    public void rejectNextDelete() {
        this.rejectNextDelete = true;
    }

    public void nextConnectionStateWillBe(EvolutionConnectionState state) {
        this.nextConnectionState = state;
    }

    public List<String> createInstanceCalls() {
        return createInstanceCalls;
    }

    public List<String> connectionStateCalls() {
        return connectionStateCalls;
    }

    public List<String> deleteInstanceCalls() {
        return deleteInstanceCalls;
    }

    public void reset() {
        createInstanceCalls.clear();
        connectionStateCalls.clear();
        deleteInstanceCalls.clear();
        nextConnectionState = EvolutionConnectionState.CONNECTING;
        rejectNextCreate = false;
        rejectNextDelete = false;
    }
}
