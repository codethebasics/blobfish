package io.sector7.blobfish.support;

import io.sector7.blobfish.provisioning.BaileyHealthChecker;
import io.sector7.blobfish.provisioning.BaileyProvisioningException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public class FakeBaileyHealthChecker implements BaileyHealthChecker {

    private final List<String> checkedBaseUrls = new ArrayList<>();
    private boolean rejectNextCheck = false;

    @Override
    public void waitUntilHealthy(String baseUrl) {
        waitUntilHealthy(baseUrl, Duration.ZERO);
    }

    @Override
    public void waitUntilHealthy(String baseUrl, Duration timeout) {
        checkedBaseUrls.add(baseUrl);
        if (rejectNextCheck) {
            rejectNextCheck = false;
            throw new BaileyProvisioningException("Instancia nunca ficou saudavel (simulado)");
        }
    }

    public void rejectNextCheck() {
        this.rejectNextCheck = true;
    }

    public List<String> checkedBaseUrls() {
        return checkedBaseUrls;
    }

    public void reset() {
        checkedBaseUrls.clear();
        rejectNextCheck = false;
    }
}
