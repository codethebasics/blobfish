package io.sector7.blobfish.support;

import io.sector7.blobfish.bailey.BaileyClient;
import io.sector7.blobfish.bailey.BaileyUnauthorizedException;
import io.sector7.blobfish.bailey.WebhookSubscription;

import java.util.ArrayList;
import java.util.List;

/** Fake do client HTTP pra Bailey - nenhum teste chama uma Bailey de verdade (AGENTS.md). */
public class FakeBaileyClient implements BaileyClient {

    public record Call(String baseUrl, String apiKeyBailey, String callbackUrl, String webhookSecret) {
    }

    private final List<Call> calls = new ArrayList<>();
    private boolean rejectAsUnauthorized = false;

    @Override
    public WebhookSubscription subscribeWebhook(String baseUrl, String apiKeyBailey, String callbackUrl, String webhookSecret) {
        calls.add(new Call(baseUrl, apiKeyBailey, callbackUrl, webhookSecret));
        if (rejectAsUnauthorized) {
            rejectAsUnauthorized = false;
            throw new BaileyUnauthorizedException("api_key_bailey sem escopo events:manage");
        }
        return new WebhookSubscription("sub-" + calls.size());
    }

    public void rejectNextSubscriptionAsUnauthorized() {
        this.rejectAsUnauthorized = true;
    }

    public List<Call> calls() {
        return calls;
    }

    public void reset() {
        calls.clear();
        rejectAsUnauthorized = false;
    }
}
