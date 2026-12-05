package io.sector7.blobfish.bailey;

/**
 * Fala com UMA instancia Bailey por HTTP (nunca acessa o Postgres dela
 * diretamente - AGENTS.md "relacao com a Bailey"). Implementacao real
 * via RestClient; fakes/mocks nos testes, nunca uma Bailey de verdade.
 */
public interface BaileyClient {

    /**
     * POST /v1/webhooks/subscriptions (INTEGRATION_GUIDE.md secao 5).
     *
     * @throws BaileyUnauthorizedException se a api_key_bailey nao tiver o escopo events:manage.
     * @throws BaileyIntegrationException  para qualquer outra falha de comunicacao.
     */
    WebhookSubscription subscribeWebhook(String baseUrl, String apiKeyBailey, String callbackUrl, String webhookSecret);
}
