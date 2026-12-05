# Blobfish API — Arquitetura

> Backend do Blobfish: SaaS multi-tenant que gerencia agentes de
> atendimento construídos sobre a Bailey. Ver `../AGENTS.md` pra
> convenções e regras; este documento é a prosa de como as peças se
> encaixam.

---

## 1. Objetivo

Dar a um cliente do Blobfish um painel onde ele:

- Cria e configura um ou mais **agentes** (cada um, por trás, uma
  instância isolada da Bailey).
- Acompanha **métricas de desempenho**: quantas atividades (leads
  capturados, atendimentos concluídos, transbordos abertos/fechados,
  perguntas sem resposta na base) cada agente processou num período.

O Blobfish **não** é onde a lógica de atendimento mora — isso é 100%
Bailey. O Blobfish é o plano de controle (quem tem acesso a quê,
quantos agentes existem, como estão indo) e o plano de observação
(agregando o que cada Bailey já relata via eventos).

---

## 2. Papéis — quem é multi-tenant, quem não é

| | Blobfish | Bailey |
|---|---|---|
| Tenancy | Multi-tenant real (N clientes, mesmo processo/banco) | Single-tenant (1 bot por instância — ADR 0011 da Bailey) |
| O que guarda | Tenants, usuários, agentes (metadados), atividades/métricas | Conversas, mensagens, KB, API keys — de **um** bot |
| Quem acessa | Humanos (login), via o painel | Sistemas (API key), via `/v1/messages` e afins |

Essa assimetria é proposital, não um descuido: a Bailey foi desenhada
pra isolamento forte por cliente (bom pra LGPD, bom pra nunca vazar
dado entre clientes por bug de tenant); o Blobfish é onde a
multi-tenancy de verdade faz sentido, porque o que ele guarda
(metadados, métricas agregadas) tem um risco bem menor de vazamento
entre tenants do que conversas de clientes finais teriam.

---

## 3. Modelo de domínio (M1)

```
Tenant (cliente do Blobfish)
  ├── User (login, pertence a um Tenant)
  └── Agent (um agente de atendimento = uma instância Bailey)
        ├── base_url, api_key_bailey, webhook_secret  (credenciais pra falar com aquela Bailey)
        └── Activity[] (eventos ingeridos via webhook da Bailey)
```

- **Tenant**: a empresa cliente do Blobfish.
- **User**: pessoa que loga no painel — pertence a um `Tenant`
  (operador do cliente) ou é um usuário interno do Blobfish
  (administração entre tenants — papel a definir quando houver caso
  real, não antecipar).
- **Agent**: um registro apontando pra uma instância Bailey já
  provisionada (M1) ou criada pelo próprio Blobfish (M2). Guarda só o
  necessário pra falar com ela: `base_url`, a API key que a Bailey
  emitiu pro Blobfish usar (escopo mínimo necessário — hoje
  `events:manage` pra assinar webhook; mais escopos conforme M2/M3
  precisarem), e o segredo HMAC da assinatura do webhook que o
  Blobfish mesmo escolhe ao se inscrever.
- **Activity**: um evento de domínio que uma Bailey reportou via
  webhook (ver seção 5) — é a matéria-prima das métricas.

---

## 4. Criar um agente (M1 — registro, não provisionamento)

Em M1, criar um agente no Blobfish **não** cria a instância Bailey —
isso é feito manualmente seguindo
`bailey/docs/PROVISIONING_RUNBOOK.md` (M2 do Blobfish automatiza essa
parte). O fluxo de M1:

```mermaid
sequenceDiagram
  participant U as Usuário (painel)
  participant B as Blobfish API
  participant BA as Bailey (já no ar)

  U->>B: POST /v1/agents {base_url, api_key_bailey}
  B->>B: salva Agent (tenant_id do usuário logado)
  B->>BA: POST /v1/webhooks/subscriptions (usando api_key_bailey)
  BA-->>B: 201 {subscription_id}
  B->>B: salva webhook_secret usado na assinatura
  B-->>U: 201 {agent_id, status: "conectado"}
```

A `api_key_bailey` fornecida pelo usuário precisa ter, no mínimo, o
escopo `events:manage` (ver `bailey/docs/INTEGRATION_GUIDE.md`, seção
2) — o Blobfish valida isso tentando a assinatura e reportando erro
claro se a chave não tiver permissão, em vez de salvar um agente que
nunca vai receber evento nenhum.

---

## 5. Ingestão de eventos → métricas

Cada Bailey entrega eventos assinados (HMAC-SHA256,
`X-Bailey-Event-Id`/`-Timestamp`/`-Signature` — mesmo esquema
documentado em `bailey/docs/INTEGRATION_GUIDE.md` seção 5) pro webhook
que o Blobfish assinou no passo anterior:

```
POST /v1/agents/{agentId}/events
```

O Blobfish verifica a assinatura com o `webhook_secret` daquele
`Agent` antes de confiar no corpo, grava como `Activity` (tipo,
timestamp, payload), e responde `200` — sem isso, a Bailey reagenda
com backoff e eventualmente marca como morta (DLQ), disparando o
`AlertPort` dela, não um alerta do Blobfish.

**Catálogo de eventos que a Bailey emite hoje** (ver
`bailey/docs/FLOW_DIAGRAMS.md`, seção 6): `reply.generated`,
`handoff.requested`, `handoff.released`, `conversation.closed`,
`kb.miss`, `lead.qualified`. "Atividade concluída com sucesso" em M1 é
uma leitura direta desses tipos — ex. `lead.qualified` conta como
lead capturado, `conversation.closed` como atendimento encerrado.
Métricas mais sofisticadas (taxa de resolução sem transbordo, tempo
médio de atendimento) são agregações sobre esses mesmos eventos, não
exigem nenhum evento novo na Bailey pra M1.

---

## 6. Autenticação

- **Usuário do painel → Blobfish**: login com e-mail/senha, Blobfish
  devolve um JWT (stateless, pensado pra um frontend SPA). Sem sessão
  de servidor.
- **Blobfish → Bailey**: API key emitida pela própria Bailey daquele
  agente (fornecida pelo usuário ao registrar o agente, ou gerada pelo
  Blobfish via `BAILEY_SECURITY_BOOTSTRAP_API_KEY` quando M2
  automatizar o provisionamento).
- **Bailey → Blobfish** (webhook): HMAC por agente, não JWT — é
  máquina-a-máquina, mesmo padrão que a Bailey já usa pra entregar
  pra qualquer assinante.

---

## 7. Fora de escopo em M1 (deliberado)

- Provisionar a instância Bailey de verdade (container, banco) — M2.
- UI de conexão de canal (QR do Evolution, onboarding Meta) — M3.
- Billing/planos/limites de uso.
- Qualquer lógica de atendimento, prompt, ferramenta — isso nunca
  entra no Blobfish, é território exclusivo da Bailey.

---

## 8. Integração com Google Calendar (anotado, não decidido)

Mencionado como necessidade futura da **Bailey** (não do Blobfish) —
um agente precisar criar/consultar eventos de agenda. Registrado aqui
só pra não se perder: a Bailey já tem um mecanismo de ferramentas
(`ToolPort`), com duas formas hoje — `http-tool` genérica (cabeçalhos
estáticos) ou ferramenta nativa em Java (como `CollectLeadTool`).
Google Calendar usa OAuth2 por usuário/calendário, que não cabe no
modelo de `http-tool` (pensado pra chave estática) — provavelmente
exigiria uma ferramenta nativa nova com seu próprio fluxo OAuth, não
MCP necessariamente (a Bailey não tem hoje um cliente MCP; adotar MCP
seria uma decisão de arquitetura própria, com adapter novo). Não
decidido, não implementado — ver ADR quando essa decisão for tomada.
