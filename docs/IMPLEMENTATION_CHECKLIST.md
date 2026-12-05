# Implementation Checklist — Blobfish API

Checklist de implementação do backend do Blobfish. Ver `../AGENTS.md`
pras convenções e `ARCHITECTURE.md` pro desenho completo. Marcos
seguem a mesma disciplina da Bailey: cada marco só é fechado com
`mvn verify` passando e os itens abaixo marcados.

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
- [x] `DELETE /v1/agents/{id}` — remove o registro local. **Gap
      conhecido**: a Bailey ainda não expõe um endpoint de
      cancelamento de assinatura de webhook (`INTEGRATION_GUIDE.md`
      seção 5 só documenta `POST`), então a assinatura fica órfã do
      lado da Bailey até esse endpoint existir — decisão tomada
      explicitamente, não um descuido.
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
| 2026-12-04 | master | M1 completo: infraestrutura base, tenants/usuários/login JWT, isolamento por tenant, CRUD de agentes + `BaileyClient`, ingestão de eventos com HMAC + idempotência, métricas por agente/tenant, CI. `mvn verify` passando (15 testes). Gap conhecido: `DELETE /v1/agents/{id}` não cancela a assinatura na Bailey (ver nota na seção Agentes). |
| — | — | (Entrada anterior, pré-M1): só `AGENTS.md` e docs de arquitetura criados até aqui. |
