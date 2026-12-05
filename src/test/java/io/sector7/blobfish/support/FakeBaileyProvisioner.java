package io.sector7.blobfish.support;

import io.sector7.blobfish.provisioning.BaileyProvisioner;
import io.sector7.blobfish.provisioning.BaileyProvisioningException;
import io.sector7.blobfish.provisioning.ProvisionedBaileyInstance;
import io.sector7.blobfish.provisioning.ProvisioningRequest;

import java.util.ArrayList;
import java.util.List;

/** Fake do BaileyProvisioner - nenhum teste de orquestracao sobe Docker de verdade (isso ja e provado nos testes do proprio provisionador). */
public class FakeBaileyProvisioner implements BaileyProvisioner {

    private final List<ProvisioningRequest> provisionCalls = new ArrayList<>();
    private final List<ProvisioningRequest> reconfigureCalls = new ArrayList<>();
    private final List<String> deprovisionedAgentIds = new ArrayList<>();
    private boolean rejectNextProvision = false;
    private boolean rejectNextReconfigure = false;

    @Override
    public ProvisionedBaileyInstance provision(ProvisioningRequest request) {
        provisionCalls.add(request);
        if (rejectNextProvision) {
            rejectNextProvision = false;
            throw new BaileyProvisioningException("Falha simulada de provisionamento");
        }
        int fakePort = 10000 + provisionCalls.size();
        return new ProvisionedBaileyInstance(
                request.agentId(), "http://localhost:" + fakePort, fakePort, fakePort + 1, "fake-network-" + request.agentId());
    }

    @Override
    public ProvisionedBaileyInstance reconfigure(ProvisioningRequest request) {
        reconfigureCalls.add(request);
        if (rejectNextReconfigure) {
            rejectNextReconfigure = false;
            throw new BaileyProvisioningException("Falha simulada de reconfiguracao");
        }
        int fakePort = 20000 + reconfigureCalls.size();
        return new ProvisionedBaileyInstance(
                request.agentId(), "http://localhost:" + fakePort, fakePort, fakePort + 1, "fake-network-" + request.agentId());
    }

    @Override
    public void deprovision(String agentId) {
        deprovisionedAgentIds.add(agentId);
    }

    public void rejectNextProvision() {
        this.rejectNextProvision = true;
    }

    public void rejectNextReconfigure() {
        this.rejectNextReconfigure = true;
    }

    public List<ProvisioningRequest> provisionCalls() {
        return provisionCalls;
    }

    public List<ProvisioningRequest> reconfigureCalls() {
        return reconfigureCalls;
    }

    public List<String> deprovisionedAgentIds() {
        return deprovisionedAgentIds;
    }

    public void reset() {
        provisionCalls.clear();
        reconfigureCalls.clear();
        deprovisionedAgentIds.clear();
        rejectNextProvision = false;
        rejectNextReconfigure = false;
    }
}
