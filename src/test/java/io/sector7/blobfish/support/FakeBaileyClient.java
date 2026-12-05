package io.sector7.blobfish.support;

import io.sector7.blobfish.bailey.BaileyClient;
import io.sector7.blobfish.bailey.BaileyIntegrationException;
import io.sector7.blobfish.bailey.BaileyUnauthorizedException;
import io.sector7.blobfish.bailey.WebhookSubscription;

import java.util.ArrayList;
import java.util.List;

/** Fake do client HTTP pra Bailey - nenhum teste chama uma Bailey de verdade (AGENTS.md). */
public class FakeBaileyClient implements BaileyClient {

    public record Call(String baseUrl, String apiKeyBailey, String callbackUrl, String webhookSecret) {
    }

    public record UnsubscribeCall(String baseUrl, String apiKeyBailey, String subscriptionId) {
    }

    private final List<Call> calls = new ArrayList<>();
    private final List<UnsubscribeCall> unsubscribeCalls = new ArrayList<>();
    private boolean rejectAsUnauthorized = false;
    private boolean rejectNextUnsubscribe = false;

    @Override
    public WebhookSubscription subscribeWebhook(String baseUrl, String apiKeyBailey, String callbackUrl, String webhookSecret) {
        calls.add(new Call(baseUrl, apiKeyBailey, callbackUrl, webhookSecret));
        if (rejectAsUnauthorized) {
            rejectAsUnauthorized = false;
            throw new BaileyUnauthorizedException("api_key_bailey sem escopo events:manage");
        }
        return new WebhookSubscription("sub-" + calls.size());
    }

    @Override
    public void unsubscribeWebhook(String baseUrl, String apiKeyBailey, String subscriptionId) {
        unsubscribeCalls.add(new UnsubscribeCall(baseUrl, apiKeyBailey, subscriptionId));
        if (rejectNextUnsubscribe) {
            rejectNextUnsubscribe = false;
            // Simula o 404 de hoje: a Bailey ainda nao tem esse endpoint
            // (IMPLEMENTATION_CHECKLIST.md).
            throw new BaileyIntegrationException("Bailey recusou o cancelamento do webhook", null);
        }
    }

    public void rejectNextSubscriptionAsUnauthorized() {
        this.rejectAsUnauthorized = true;
    }

    public void rejectNextUnsubscribe() {
        this.rejectNextUnsubscribe = true;
    }

    public List<Call> calls() {
        return calls;
    }

    public List<UnsubscribeCall> unsubscribeCalls() {
        return unsubscribeCalls;
    }

    public void reset() {
        calls.clear();
        unsubscribeCalls.clear();
        rejectAsUnauthorized = false;
        rejectNextUnsubscribe = false;
    }
}
