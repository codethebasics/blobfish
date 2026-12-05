# Implementation Checklist — Blobfish API

Checklist de implementação do backend do Blobfish. Ver `../AGENTS.md`
pras convenções e `ARCHITECTURE.md` pro desenho completo. Marcos
seguem a mesma disciplina da Bailey: cada marco só é fechado com
`mvn verify` passando e os itens abaixo marcados.

## Regra de processo

**Cada item não marcado deste checklist é implementado em uma branch
própria**, criada a partir de `develop`: `feature/<nome-descritivo>`
(slug sugerido ao lado de cada item, quando já definido). A branch é
criada antes da primeira edição de arquivo. Ao concluir: commit na
feature branch, checkout pra `develop`, merge `--no-ff`, push de
`develop` pro remoto, branch local apagada.

**Este documento é atualizado na mesma sessão em que o item é
concluído** — nunca depois, como tarefa separada. Isso inclui marcar
o checkbox e escrever a entrada em "Histórico" (o que foi feito + que
problema resolve). Um item só é considerado concluído quando o
documento também reflete isso.

Se a implementação exigir uma mudança do lado da Bailey (repositório
irmão, `../../bailey/bailey`), essa mudança **não** é feita por quem
trabalha neste repositório — só um resumo da necessidade (endpoint,
contrato, escopo) é produzido pra quem mantém a Bailey implementar lá.

## M1 — Fundação (tenants, usuários, agentes, ingestão, métricas)

### Infraestrutura base

- [x] `pom.xml` — Spring Boot 4.x, Java 25, Postgres driver, Flyway,
      Spring Security, `spring-boot-starter-validation`.
- [x] `mvnw`/`mvnw.cmd` gerados e commitados com bit de execução
      (`git update-index --chmod=+x mvnw`) — ver lição aprendida na
      Bailey, `AGENTS.md`.
- [x] `docker/docker-compose.yml` — Postgres + app, seguindo o mesmo
      padrão `image:`+`build:` da Bailey (pull por padrão, `--build`
      pra dev local).
- [x] `docker/.env.example` — sem segredo real, todas as variáveis
      documentadas com comentário.
- [x] Migração Flyway inicial (`V1__schema_base.sql`): `tenants`,
      `users`, `agents`, `activities`.
- [x] `.github/workflows/docker-publish.yml` — mesmo padrão da
      Bailey (CI com `mvn verify`, publica em `ghcr.io` no push pra
      `develop` e em tags de marco).

### Tenants e usuários

- [x] Entidade `Tenant` (id, nome, criado_em).
- [x] Entidade `User` (id, tenant_id, email, senha com hash, papel).
- [x] `POST /v1/auth/login` — valida credenciais, devolve JWT.
- [x] Filtro de segurança: todo endpoint autenticado resolve o
      `tenant_id` do usuário logado a partir do JWT, nunca de um
      parâmetro da requisição (evita um tenant acessar dado de outro
      só trocando um id na URL).
- [x] Teste: usuário do tenant A não consegue ler/alterar recurso do
      tenant B, mesmo sabendo o id.

### Agentes

- [x] Entidade `Agent` (id, tenant_id, nome, base_url,
      api_key_bailey — cifrada em repouso, webhook_secret, status).
- [x] `POST /v1/agents` — valida a `api_key_bailey` chamando a Bailey
      de verdade (ver `ARCHITECTURE.md` seção 4), assina o webhook,
      salva.
- [x] `GET /v1/agents` / `GET /v1/agents/{id}` — só do tenant logado.
- [x] `DELETE /v1/agents/{id}` — remove o registro local.
- [x] Lado do Blobfish: guarda o `subscription_id` devolvido pela
      Bailey (coluna `bailey_webhook_subscription_id`, `V2`) e chama
      `DELETE /v1/webhooks/subscriptions/{id}` nela antes de remover o
      agente — best-effort (se a Bailey recusar ou estiver fora do
      ar, loga e remove o registro local assim mesmo, não trava o
      tenant) — `feature/agent-webhook-unsubscribe-on-delete`.
- [x] Lado da Bailey: `DELETE /v1/webhooks/subscriptions/{id}`
      (escopo `events:manage`, `204`/`404`/`400` — commit `fd1f539`,
      merge `e5b49a4` em `develop`/`master` da Bailey). Contrato
      confere com o que o `RestClientBaileyClient` do Blobfish já
      chamava — nenhuma mudança de código necessária deste lado.
      **`DELETE /v1/agents/{id}` agora cancela a assinatura de
      verdade de ponta a ponta.**
- [x] Client HTTP pra Bailey: interface própria (`BaileyClient`),
      implementação real via `RestClient` + fake/mock nos testes —
      nenhum teste chama uma Bailey de verdade (`AGENTS.md`).

### Ingestão de eventos

- [x] `POST /v1/agents/{agentId}/events` — valida assinatura HMAC
      com o `webhook_secret` do agente antes de processar o corpo.
- [x] Entidade `Activity` (id, agent_id, tipo, payload, ocorrido_em).
- [x] Idempotência por `X-Bailey-Event-Id` — evento repetido (reentrega
      por timeout) não duplica `Activity`.
- [x] Teste: assinatura inválida → `401`, sem gravar nada.

### Métricas

- [x] `GET /v1/agents/{agentId}/metrics?from=&to=` — contagem de
      `Activity` por tipo no período.
- [x] `GET /v1/tenants/me/metrics?from=&to=` — agregado de todos os
      agentes do tenant logado.

## M2 — Provisionamento automatizado (não iniciado)

- [ ] Blobfish cria a instância Bailey (container) em vez de só
      registrar uma já existente — segue
      `bailey/docs/PROVISIONING_RUNBOOK.md` como fonte de verdade da
      sequência.

## M3 — Conexão de canal via painel (não iniciado)

- [ ] UI de pareamento Evolution (QR) dentro do Blobfish.
- [ ] Onboarding WhatsApp Cloud API (Embedded Signup da Meta).

## Histórico

| Data | Branch | O que mudou |
|---|---|---|
| 2026-12-05 | develop (sem branch — só doc) | Bailey implementou `DELETE /v1/webhooks/subscriptions/{id}` (commit `fd1f539`, merge `e5b49a4`), fechando o gap deixado em aberto na entrada anterior. Conferido contra o que o `RestClientBaileyClient` do Blobfish já chamava — contrato idêntico, nenhuma mudança de código necessária aqui. `DELETE /v1/agents/{id}` agora cancela a assinatura de ponta a ponta. |
| 2026-12-05 | `feature/agent-webhook-unsubscribe-on-delete` | Ao remover um agente, o Blobfish agora tenta cancelar a assinatura do webhook na Bailey (guarda o `subscription_id` desde a criação, coluna nova `V2__agents_webhook_subscription_id.sql`). Best-effort: falha ao cancelar não bloqueia a remoção local. Resolve a dívida deixada no M1 do lado do Blobfish — o lado da Bailey (o endpoint `DELETE` em si) continua pendente, ver item acima e resumo entregue à parte. `mvn verify` passando (16 testes). |
| 2026-12-04 | master | M1 completo: infraestrutura base, tenants/usuários/login JWT, isolamento por tenant, CRUD de agentes + `BaileyClient`, ingestão de eventos com HMAC + idempotência, métricas por agente/tenant, CI. `mvn verify` passando (15 testes). Gap conhecido: `DELETE /v1/agents/{id}` não cancela a assinatura na Bailey (ver nota na seção Agentes). |
| — | — | (Entrada anterior, pré-M1): só `AGENTS.md` e docs de arquitetura criados até aqui. |
