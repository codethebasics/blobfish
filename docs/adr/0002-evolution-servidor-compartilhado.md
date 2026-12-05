# 0002 — Servidor Evolution compartilhado, não um por cliente

- **Status:** Aceita
- **Data:** 2026-12-05
- **Contexto:** M3 (conexão de canal via painel) exige decidir a
  topologia do servidor Evolution (WhatsApp self-hosted) usado pelo
  `EvolutionClient` — bloqueava os itens de implementação do
  checklist.

## Contexto

A Evolution API é multi-tenant por natureza — um processo (com seu
próprio Postgres/Redis) aguenta várias `instance` (um número de
WhatsApp cada) ao mesmo tempo. Havia duas opções:

1. **Um servidor Evolution compartilhado**: o Blobfish configura um
   único `EVOLUTION_BASE_URL`/`EVOLUTION_GLOBAL_API_KEY` e cria uma
   `instance` por agente dentro dele.
2. **Um servidor Evolution por cliente**: mesmo modelo de N-instâncias-
   isoladas já adotado pra Bailey (ADR 0011 da Bailey) — cada agente
   que usa o canal Evolution ganha seu próprio Evolution+Postgres+
   Redis, provisionados junto com o container da Bailey.

## Decisão

**Compartilhado.** Um servidor Evolution só, configurado globalmente
no Blobfish; cada agente ganha sua própria `instance` dentro dele.

## Motivo

- **O raio de explosão é menor do que parece.** A Evolution guarda
  sessão/autenticação do WhatsApp (tokens do Baileys) — não conversas
  nem dados de contato de clientes finais, que continuam 100%
  isolados por agente no Postgres da própria Bailey (`ARCHITECTURE.md`
  seções 2-3). Compartilhar o Evolution não reabre o isolamento que
  já existe pro que de fato importa (histórico de conversa, dados
  pessoais via LGPD).
- **Zero infraestrutura nova pra construir agora.** Compartilhado
  significa que `EvolutionClient` só chama a API REST de um servidor
  já rodando — exatamente o escopo que os itens do checklist (criar
  `instance`, buscar QR, checar status) já descrevem. Um servidor por
  cliente exigiria provisionar Evolution+Postgres+Redis por agente,
  escopo de automação bem maior, não pedido ainda.
- **Decisão reversível, não arquitetural.** A interface do
  `EvolutionClient` é idêntica nos dois modelos — só muda de onde vem
  a configuração do servidor que ele chama (global vs. por tenant).
  Migrar pra isolamento por cliente fica pra quando um cliente
  específico exigir — marco novo e deliberado, não um retrofit sob
  pressão.

## Consequências

- `EvolutionClient` recebe `EVOLUTION_BASE_URL`/`EVOLUTION_GLOBAL_API_KEY`
  como configuração do próprio Blobfish (`blobfish.evolution.*`,
  análogo a `blobfish.provisioning.*`), não por tenant/agente.
- Cada agente guarda só o nome da sua `instance` + a API key daquela
  instance especificamente (devolvida pela Evolution ao criar) —
  cifrada em repouso, mesmo padrão de `api_key_bailey`.
- Se o volume de agentes crescer o suficiente pra um servidor
  Evolution só se tornar gargalo, ou um cliente específico exigir
  isolamento forte de dados de sessão do WhatsApp, revisitar como
  marco novo — não implementar provisionamento de Evolution por
  cliente adiantado "só por garantia".
