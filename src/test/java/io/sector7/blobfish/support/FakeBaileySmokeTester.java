package io.sector7.blobfish.support;

import io.sector7.blobfish.provisioning.BaileySmokeTester;
import io.sector7.blobfish.provisioning.SmokeTestFailedException;

import java.util.ArrayList;
import java.util.List;

public class FakeBaileySmokeTester implements BaileySmokeTester {

    public record Call(String baseUrl, String apiKeyBailey, String botId) {
    }

    private final List<Call> calls = new ArrayList<>();
    private boolean rejectNextVerify = false;

    @Override
    public void verify(String baseUrl, String apiKeyBailey, String botId) {
        calls.add(new Call(baseUrl, apiKeyBailey, botId));
        if (rejectNextVerify) {
            rejectNextVerify = false;
            throw new SmokeTestFailedException("Smoke test falhou (simulado)");
        }
    }

    public void rejectNextVerify() {
        this.rejectNextVerify = true;
    }

    public List<Call> calls() {
        return calls;
    }

    public void reset() {
        calls.clear();
        rejectNextVerify = false;
    }
}
