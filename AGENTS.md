# AGENTS.md — Blobfish API

Contexto para agentes de IA trabalhando neste repositório. A arquitetura completa está em `docs/ARCHITECTURE.md`. Leia antes de qualquer mudança estrutural.

## O que é

O backend do **Blobfish** — o SaaS que gerencia agentes de atendimento construídos sobre a **Bailey** (`../../bailey/bailey`, repositório irmão). O Blobfish é quem um cliente final acessa pra:

1. **Criar e configurar agentes** (cada agente = uma instância da Bailey, isolada — ver `bailey/docs/adr/0011-saas-via-n-instancias-isoladas-nao-multi-tenant.md`).
2. **Ver métricas e desempenho** — quantas atividades (leads capturados, atendimentos concluídos, transbordos, etc.) cada agente conseguiu finalizar com sucesso.

**Blobfish é multi-tenant de verdade** (um cliente, muitos agentes). **Bailey não é** — cada agente dela é uma instância isolada, sem saber que o Blobfish existe. A relação é sempre numa direção: Blobfish fala com N Baileys (via API HTTP + assina webhooks de eventos); nenhuma Bailey sabe nada sobre o Blobfish ou sobre outras instâncias.

## Arquitetura em uma frase

Camadas tradicionais (`controller` → `service` → `repository`) num módulo Maven só — **decisão deliberada, diferente da Bailey**: o domínio aqui é CRUD administrativo + ingestão de eventos + agregação de métricas, não orquestração de um pipeline de IA com múltiplos adaptadores plugáveis. Hexagonal seria over-engineering pra esse caso; revisitar só se surgir complexidade de domínio real que justifique.

## Stack

Java 25, Spring Boot 4.x (mesmo ecossistema da Bailey, mesma curva de aprendizado pra quem mantém os dois). Postgres como único banco (multi-tenant por coluna `tenant_id`, não schema-por-tenant — é o padrão mais simples de operar pra esse volume). Spring Security com JWT (stateless — o frontend é uma SPA separada, `blobfish-frontend`, feita só depois do backend). Maven, `mvnw` — mesma convenção da Bailey (e a mesma lição aprendida lá: `mvnw` precisa estar commitado com bit de execução, `git update-index --chmod=+x mvnw`, senão quebra CI em runner Linux).

## Relação com a Bailey — regras que não podem ser violadas

- **Blobfish nunca embute lógica de atendimento.** Nenhum prompt, nenhuma regra de conversa, nenhum `ToolPort` — isso é 100% responsabilidade da Bailey. Blobfish só orquestra (cria/configura instâncias) e observa (ingere eventos, calcula métricas).
- **Blobfish fala com cada Bailey só por HTTP** (a API documentada em `bailey/docs/INTEGRATION_GUIDE.md`) — nunca acessa o Postgres de uma instância Bailey diretamente, mesmo sabendo a senha. Isso preserva o isolamento entre instâncias (ADR 0011 da Bailey) e evita acoplamento de schema entre os dois projetos.
- **Provisionamento automatizado de uma instância nova (M2+)** segue `bailey/docs/PROVISIONING_RUNBOOK.md` como a sequência de verdade — se esse runbook mudar, o provisionamento automatizado do Blobfish também precisa mudar.
- **Credenciais por agente** (URL base, API key da Bailey daquele agente, segredo do webhook) ficam no banco do Blobfish, nunca em texto no repositório (mesma regra 11 da Bailey).

## Testes

- TDD para lógica de negócio nova (cálculo de métricas, regras de autorização) — vermelho, verde, refatora.
- Testcontainers (Postgres) para tudo que toca banco de verdade.
- Nenhum teste chama uma Bailey real — fakes/mocks do client HTTP que fala com ela.
- Toda funcionalidade nova vem com teste. Todo bug corrigido vem com teste que o reproduz.

## Convenções

- Pacote base: `io.sector7.blobfish` (mesma convenção de grupo da Bailey — ajustar se o grupo/organização real for outro).
- Código, identificadores e commits em inglês. Mensagens ao usuário final, documentação e configs em português (pt-BR).
- JSON da API em `snake_case`; Java em `camelCase`.
- Ids com tipo próprio onde fizer sentido (`TenantId`, `AgentId`), não `String`/`Long` soltos nas fronteiras do domínio.
- Datas: `Instant` em UTC no banco e no domínio.
- Decisões de arquitetura relevantes viram ADR em `docs/adr/NNNN-titulo.md` (mesmo formato da Bailey).

## Roadmap (estado atual: M1 não iniciado)

- **M1 — Fundação**: tenants, usuários, login (JWT), CRUD de agentes (registro manual — aponta pra uma Bailey já provisionada, sem automatizar a criação do container ainda), assinatura de webhook automática ao registrar um agente, ingestão de eventos (`DomainEvent` da Bailey) como `Activity`, API de métricas básica (contagem por tipo de evento/agente/período).
- **M2 — Provisionamento automatizado**: Blobfish cria a instância Bailey de verdade (Docker/K8s), não só registra uma já existente — segue `bailey/docs/PROVISIONING_RUNBOOK.md`.
- **M3 — Conexão de canal via painel**: UI de pareamento Evolution (QR) e onboarding WhatsApp Cloud API (Embedded Signup da Meta) dentro do Blobfish, chamando as respectivas APIs diretamente (Evolution/Meta) — não a Bailey, que só recebe a credencial pronta depois.
- Billing, planos, limites de uso: não definido ainda, não antecipar.

Ao implementar, não antecipe marcos futuros. Entregue o marco atual completo e testado, deixando as portas prontas para os próximos.
