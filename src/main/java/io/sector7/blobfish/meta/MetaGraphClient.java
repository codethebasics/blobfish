package io.sector7.blobfish.meta;

/**
 * Fala com a Graph API da Meta pra completar o Embedded Signup do
 * lado do Tech Provider (ARCHITECTURE.md M3, AGENTS.md roadmap - o
 * Blobfish chama a Meta diretamente, a Bailey so recebe a credencial
 * pronta depois). Implementacao real via `RestClient`; fake nos
 * testes, mesmo padrao de `EvolutionClient`/`BaileyClient`.
 *
 * <p><b>Nota sobre escopo</b>: {@code phone_number_id}/{@code waba_id}
 * NAO sao descobertos por aqui - o SDK JS do Embedded Signup ja
 * devolve os dois direto pro frontend no evento
 * {@code WA_EMBEDDED_SIGNUP}, que repassa pro backend junto com o
 * {@code code} (item seguinte do checklist). Este client so troca o
 * {@code code} por um token e assina o app na WABA do cliente.
 *
 * <p><b>Nota de verificacao</b>: os dois endpoints abaixo foram
 * confirmados contra a doc oficial da Meta (developers.facebook.com,
 * "Onboarding business customers as a Tech Provider") - nomes de
 * parametro, metodo HTTP e header de autenticacao batem exatamente
 * com o que esta implementado aqui. Unica divergencia entre fontes:
 * o TTL exato do {@code code} (varia entre "~30 segundos" e "5
 * minutos" dependendo da fonte, a doc oficial nao afirma um numero) -
 * irrelevante pro codigo, ja que a troca e feita assim que o backend
 * recebe o {@code code}, nunca guardado pra uso posterior.
 */
public interface MetaGraphClient {

    /**
     * GET /oauth/access_token?client_id=&client_secret=&code= - troca
     * o {@code code} (curto - ver nota de verificacao da classe) por
     * um token de negocio do cliente.
     */
    String exchangeCodeForToken(String code);

    /**
     * POST /{wabaId}/subscribed_apps - assina este app pra receber os
     * webhooks da WABA do cliente (obrigatorio pra Bailey conseguir
     * receber mensagens depois que a credencial for entregue a ela).
     */
    void subscribeApp(String wabaId, String accessToken);
}
