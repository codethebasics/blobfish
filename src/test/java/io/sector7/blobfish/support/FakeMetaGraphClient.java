package io.sector7.blobfish.support;

import io.sector7.blobfish.meta.MetaGraphClient;
import io.sector7.blobfish.meta.MetaIntegrationException;

import java.util.ArrayList;
import java.util.List;

/** Fake do MetaGraphClient - nenhum teste de orquestracao chama a Graph API de verdade. */
public class FakeMetaGraphClient implements MetaGraphClient {

    private final List<String> exchangeCodeForTokenCalls = new ArrayList<>();
    private final List<String> subscribeAppWabaIds = new ArrayList<>();
    private boolean rejectNextExchange = false;
    private boolean rejectNextSubscribe = false;

    @Override
    public String exchangeCodeForToken(String code) {
        exchangeCodeForTokenCalls.add(code);
        if (rejectNextExchange) {
            rejectNextExchange = false;
            throw new MetaIntegrationException("Falha simulada ao trocar o code por um token", null);
        }
        return "fake-token-" + exchangeCodeForTokenCalls.size();
    }

    @Override
    public void subscribeApp(String wabaId, String accessToken) {
        subscribeAppWabaIds.add(wabaId);
        if (rejectNextSubscribe) {
            rejectNextSubscribe = false;
            throw new MetaIntegrationException("Falha simulada ao assinar o app na WABA", null);
        }
    }

    public void rejectNextExchange() {
        this.rejectNextExchange = true;
    }

    public void rejectNextSubscribe() {
        this.rejectNextSubscribe = true;
    }

    public List<String> exchangeCodeForTokenCalls() {
        return exchangeCodeForTokenCalls;
    }

    public List<String> subscribeAppWabaIds() {
        return subscribeAppWabaIds;
    }

    public void reset() {
        exchangeCodeForTokenCalls.clear();
        subscribeAppWabaIds.clear();
        rejectNextExchange = false;
        rejectNextSubscribe = false;
    }
}
