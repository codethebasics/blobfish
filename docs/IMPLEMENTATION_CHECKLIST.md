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

## M2 — Provisionamento automatizado (completo)

Decisão de arquitetura já tomada do lado da Bailey: ADR
`bailey/docs/adr/0011-saas-via-n-instancias-isoladas-nao-multi-tenant.md`
— o painel (este repositório) é responsável por gerar a configuração
de cada agente, provisionar banco, subir o container, gerar a API key
inicial e monitorar a saúde de cada instância; a Bailey já fez a parte
dela (M6 do checklist dela: bootstrap de API key sem acesso a banco,
config por agente via `spring.config.additional-location`, portas
parametrizadas, imagem publicada em `ghcr.io/codethebasics/bailey`).
`bailey/docs/PROVISIONING_RUNBOOK.md` é a fonte de verdade da sequência
manual que esta automação substitui.

- [x] **Decisão: origem das chaves de IA por instância — BYOK.** Cada
      tenant informa suas próprias `anthropic_api_key`/`openai_api_key`
      ao criar um agente provisionado (cifradas em repouso, mesmo
      padrão de `api_key_bailey`). Blobfish não absorve esse custo por
      ora — sem billing/medição de uso por tenant hoje, um pool
      compartilhado seria risco de abuso sem controle. Ver
      `docs/adr/0001-byok-chaves-de-ia-por-tenant.md`.

**Itens de implementação** (cada um numa branch própria, ver "Regra de
processo"; ordem sugerida — infraestrutura primeiro, depois a API
de criação, depois decomissionamento):

- [x] `BaileyProvisioner`: porta própria (interface, ao lado de
      `BaileyClient`) + implementação real via **CLI do `docker`**
      (subprocess) — não `docker-java`: esta máquina já mostrou
      incompatibilidade entre clientes Docker Java antigos e o Docker
      Desktop atual, enquanto o CLI funciona sem configuração extra
      (ver memória de ambiente). Cria uma network isolada por agente,
      aloca `DB_PORT`/`APP_PORT` livres no host, sobe `postgres`
      (`pgvector/pgvector:pg17`, mesma imagem da Bailey) e espera
      `pg_isready` antes do `app` (imagem publicada, repositório
      configurável via `blobfish.provisioning.image-repository`).
      Rollback automático se qualquer etapa falhar. Testado contra o
      Docker real desta máquina, sem fake — `feature/bailey-docker-provisioner`.
- [x] Geração do config por agente: `BotConfigYaml` renderiza o
      fragmento `bailey.bot` (id entre aspas, `system-prompt` como
      bloco literal — sem lib de YAML, forma fixa e pequena; prompt
      mínimo padrão quando não informado), `AgentConfigFileGenerator`
      escreve num arquivo por agente no host. `BaileyProvisioner`
      ganhou `volumeMounts` (sempre read-only) pra montar esse arquivo
      em `/config/bot.yml` via `SPRING_CONFIG_ADDITIONAL_LOCATION`
      (já suportado pela Bailey desde M6 dela). Provado de ponta a
      ponta contra o Docker real (sobe container, monta, confere o
      conteúdo por dentro via `docker exec cat`). Ainda sem
      ferramentas (`tools`) no fragmento gerado —
      `feature/bailey-agent-config-template`.
- [x] `ProvisioningCredentialsGenerator`: gera
      `BAILEY_SECURITY_BOOTSTRAP_API_KEY` forte (32 bytes/256 bits hex
      — a Bailey cria a primeira API key sozinha no boot com ela, M6
      dela) e um `DB_PASSWORD` interno (`KeyGenerators`, mesmo padrão
      já usado pra `webhook_secret`); repassa `anthropic_api_key`/
      `openai_api_key` fornecidas pelo tenant (BYOK,
      `docs/adr/0001-byok-chaves-de-ia-por-tenant.md`) como
      `ANTHROPIC_API_KEY`/`OPENAI_API_KEY` sem guardá-las em nenhum
      outro lugar. Falha com `MissingTenantAiKeysException` se
      faltar alguma das duas chaves de IA — antes de gastar um
      container, não depois (ADR 0001) —
      `feature/bailey-instance-credentials`.
- [x] `BaileyHealthChecker`: espera `/actuator/health` responder 200
      antes de considerar a instância pronta — mesmo contrato do
      `healthcheck` do `docker-compose.yml` da Bailey (`curl -f`),
      checado do host via a porta já mapeada em vez de dentro do
      container. Docker-agnóstica de propósito (só faz polling HTTP) —
      testada contra um `HttpServer` do JDK, não um container real; a
      prova com a imagem de verdade é o teste de ponta a ponta (último
      item deste marco) — `feature/bailey-provisioning-healthcheck`.
- [x] `POST /v1/agents` ganha um modo "provisionar": mesmo endpoint,
      escolhido por forma (`CreateAgentRequest.isManualRegistration()`
      — sem `base_url`/`api_key_bailey`, recebe `anthropic_api_key`/
      `openai_api_key` do tenant, BYOK). `AgentService.createProvisioned`
      junta tudo dos itens acima: gera credenciais, escreve o config,
      provisiona, espera saudável, e reaproveita o mesmo
      `subscribeAndSave` do registro manual (extraído do `create()`
      existente). Rollback (`deprovision`) se qualquer etapa falhar
      depois que os containers já subiram. `BaileyHealthChecker`
      virou interface (`HttpBaileyHealthChecker` é a implementação
      real) pra poder ser fake nos testes de orquestração —
      `feature/agent-provisioned-creation`.
- [x] `BaileySmokeTester`: `POST /v1/messages` sintético
      (`INTEGRATION_GUIDE.md` seção 3, `PROVISIONING_RUNBOOK.md` passo
      5) depois da assinatura do webhook — prova que a instância
      processa de verdade (chama o provedor de IA), não só que o
      processo subiu (o health check não cobre chave de IA
      inválida/sem crédito, a Bailey sobe sem validar isso). Falha
      **não** desprovisiona — nesse ponto a instância já existe e já
      foi assinada — só marca o agente como `FAILED`
      (`Agent.markFailed()`) em vez de `CONNECTED`, pro tenant
      conseguir ver/corrigir em vez de só receber um erro sem nada
      salvo — `feature/agent-provisioning-smoke-test`.
- [x] Decomissionamento: `Agent.provisioned` (coluna nova, `V3`)
      distingue um agente provisionado pelo Blobfish de um registrado
      manualmente. `DELETE /v1/agents/{id}` agora também chama
      `baileyProvisioner.deprovision()` quando `provisioned=true`,
      além de tentar cancelar o webhook (já existente). O postgres
      provisionado não usa volume nomeado — remover o container já
      descarta os dados junto, sem passo separado. **LGPD, limitação
      deliberada**: não automatizei exportar/apagar contatos por
      `externalId` antes de descartar (seção "Decomissionar uma
      instância" do runbook) porque a Bailey não expõe um jeito de
      listar todos os contatos de uma instância (só export/delete por
      id já conhecido) — decisão de reter ou não os dados continua
      manual, do lado de quem opera — `feature/agent-deprovision-on-delete`.
- [x] Teste de ponta a ponta: sobe a imagem **real** da Bailey
      (`ghcr.io/codethebasics/bailey:develop`, não mais o stand-in
      `postgres:17-alpine` usado nos outros testes) via Docker de
      verdade — prova Flyway migrando, `BotBootstrap`, config por
      agente montado via volume, e `/actuator/health` respondendo
      saudável. No processo, expôs e corrigiu um bug real:
      `DockerCliBaileyProvisioner` montava `DB_URL` com o *nome* do
      container postgres, dependendo do DNS embutido do Docker na
      network — esta máquina de dev tem um bug conhecido (Docker
      Desktop + WSL2, MTU/"Message too long" no resolver `127.0.0.11`)
      que quebra essa resolução. Corrigido para resolver e usar o
      **IP** do container direto (`docker inspect`), que não depende
      dessa camada — mais robusto independente do ambiente.
      **Limitação deliberada**: não exercita o smoke test real
      (`POST /v1/messages`) nem entrega de webhook — ambos dependem
      de credenciais reais da Anthropic/OpenAI e de uma URL de
      callback alcançável, não disponíveis neste ambiente. Essas duas
      etapas continuam cobertas por fakes em `AgentControllerTest`.
      Parte do item anterior, sem branch própria.

**M2 completo.** `mvn verify` passando (43 testes). Próximo marco: M3.

## M3 — Conexão de canal via painel (não iniciado)

O Blobfish chama a Evolution/Meta **diretamente** (AGENTS.md roadmap)
— a Bailey só recebe a credencial pronta depois, nunca participa do
pareamento. Ver `bailey/docs/INTEGRATION_GUIDE.md` seção 6 (canais já
integrados) e `bailey/docs/PROVISIONING_RUNBOOK.md` ("Testar o canal
Evolution localmente" + "Como isso funcionaria em produção").

**Nota de escopo, não bloqueio:** conectar um canal via painel só
funciona de ponta a ponta pra agentes **provisionados** pelo Blobfish
(M2) — pra entregar a credencial pra Bailey é preciso atualizar as
variáveis de ambiente do container e recriar o container `app` (sem
tocar no `postgres`, que não é afetado — ADR 0011 da Bailey:
"mudar a configuração de um agente já criado... exige recriar o
container"). Pra um agente **registrado manualmente** (M1), o
Blobfish não controla aquele container — o máximo possível é fazer o
pareamento/Embedded Signup e **mostrar** a credencial resultante pro
operador configurar manualmente do lado dele. Os itens abaixo
assumem agentes provisionados; registrados manualmente ficam sem essa
UI por ora, não é um gap a fechar neste marco.

**Bloqueios de produto, não técnicos — resolver antes dos itens
marcados:**

- [x] **Decisão: topologia do servidor Evolution — compartilhado.**
      Um servidor Evolution só, configurado globalmente no Blobfish
      (`blobfish.evolution.base-url`/`global-api-key`); cada agente
      ganha sua própria `instance` dentro dele. Raio de explosão
      menor do que parece — a Evolution só guarda sessão/autenticação
      do WhatsApp, não conversas/contatos (isso continua isolado por
      agente no Postgres da própria Bailey). Ver
      `docs/adr/0002-evolution-servidor-compartilhado.md`.
- [x] **Pré-requisito externo: conta de desenvolvedor Meta.** Embedded
      Signup exige um app registrado em developers.facebook.com com o
      produto WhatsApp configurado (App ID/App Secret do *Blobfish*,
      não por agente) e verificação de negócio da Meta — isso é
      configuração de conta fora do código, não algo que se
      implementa. Confirmado pelo usuário que a conta já existe —
      itens de WhatsApp Cloud abaixo liberados.

**Itens de implementação** (cada um numa branch própria; Evolution
primeiro — não depende de verificação de negócio externa):

### Evolution (WhatsApp self-hosted)

- [x] `EvolutionClient` (porta + implementação real via `RestClient`,
      fake nos testes, mesmo padrão de `BaileyClient`): `createInstance`
      (`POST /instance/create`, devolve hash/QR em base64) e
      `connectionState` (`GET /instance/connectionState/{instanceName}`,
      `OPEN`/`CLOSE`/`CONNECTING`). Shape da resposta confirmado contra
      a documentação oficial antes de implementar. Testado contra um
      `HttpServer` do JDK fazendo de conta de Evolution (mesmo padrão
      de `HttpBaileyHealthCheckerTest`) — `feature/evolution-client`.
- [x] Persistir credenciais Evolution por agente: colunas novas em
      `agents` (`V4`) — `evolution_instance_name` (não é segredo, só
      identificador) e `evolution_api_key` (cifrada em repouso).
      `ApiKeyBaileyConverter` renomeado pra `EncryptedStringConverter`
      e reaproveitado (a lógica já era genérica, só o nome amarrava a
      um campo só) em vez de duplicar a classe. Novo método
      `Agent.connectEvolutionChannel(...)`, testado contra Postgres
      real (round-trip cifrado) — `feature/agent-evolution-credentials`.
- [x] `BaileyProvisioner.reconfigure()`: recria **só** o container
      `app` com `appEnvironment`/`volumeMounts` novos, sem tocar no
      `postgres` (continua rodando com os mesmos dados) — necessário
      pra injetar `EVOLUTION_ENABLED`/credenciais numa instância já
      provisionada. Mantém a mesma porta do host (resolvida via
      `docker inspect`, não escolhida de novo) — `Agent.baseUrl` não
      muda a cada reconfiguração. **Nota pro próximo item que
      efetivamente usa isso**: `request.dbPassword()` precisa ser a
      mesma senha do `provision()` original — ainda não persistida em
      lugar nenhum, vai precisar ser resolvido lá. Testado contra o
      Docker real (postgres mantém o mesmo container id, app ganha um
      novo mas na mesma porta) — `feature/bailey-provisioner-reconfigure`.
- [x] `POST /v1/agents/{id}/channels/evolution` inicia o pareamento:
      `EvolutionChannelService.startPairing` cria a `instance` e
      guarda a credencial no agente (`Agent.connectEvolutionChannel`)
      — o canal ainda não fica "ligado" de verdade, isso só acontece
      quando o pareamento conclui (item abaixo). Guard-rails: `422`
      se o agente não for provisionado, `409` se já tiver uma
      `instance` criada. `EvolutionPairingResponse` nunca expõe a api
      key da instance — só `instance_name`/`qr_code_base64` —
      `feature/agent-evolution-pairing-start`.
- [x] `GET /v1/agents/{id}/channels/evolution`: polling de status de
      conexão. `EvolutionChannelService.checkPairingStatus` consulta
      `EvolutionClient.connectionState`; na primeira vez que vê
      `OPEN`, reconfigura o container `app` (env
      `EVOLUTION_ENABLED`/`EVOLUTION_BASE_URL`/`EVOLUTION_INSTANCE_NAME`/
      `EVOLUTION_API_KEY` + remonta o mesmo `bot.yml` via
      `AgentConfigFileGenerator.resolvePath`) e marca
      `Agent.evolutionChannelEnabled` (coluna nova `V5`) — chamadas
      seguintes só consultam o estado, não recriam o container de
      novo. **Pendência do item anterior resolvida nesta branch, sem
      precisar de coluna nova pra senha**: `BaileyProvisioner.reconfigure()`
      foi redesenhado pra recuperar `DB_PASSWORD` do ambiente do
      container antigo (`docker inspect`) em vez de exigir a mesma
      senha de volta, e agora mescla o env novo com o antigo (não
      sobrescreve mais `ANTHROPIC_API_KEY`/`OPENAI_API_KEY`/bootstrap
      key a cada reconfiguração) — `feature/agent-evolution-pairing-complete`.
- [x] Decomissionamento: `EvolutionClient.deleteInstance` (`DELETE
      /instance/delete/{nome}`, confirmado contra a documentação
      oficial). `DELETE /v1/agents/{id}/channels/evolution` desconecta
      o canal — remove a `instance` (best-effort) e volta o agente ao
      estado "nunca pareado" (`Agent.disconnectEvolutionChannel`),
      permitindo parear de novo depois. `AgentService.deleteForTenant`
      também remove a `instance` do agente ao deletá-lo, mesmo
      espírito best-effort do cancelamento de webhook e do
      `deprovision` de container já existentes. **Limitação
      deliberada**: desconectar não desfaz a reconfiguração da Bailey
      (o container continua com o env antigo) — fora de escopo deste
      item, um pareamento novo sobrescreve essas variáveis de novo —
      `feature/agent-evolution-deprovision`.

**Evolution (WhatsApp self-hosted) completo.** Resta o pré-requisito
externo (conta de desenvolvedor Meta) antes de começar o WhatsApp
Cloud API abaixo.

### WhatsApp Cloud API (Embedded Signup da Meta)

- [x] Config da aplicação Meta do próprio Blobfish: `MetaProperties`
      (`blobfish.meta.app-id`/`app-secret`, sem default de propósito —
      segredo de infraestrutura do Blobfish, não por agente, mesmo
      padrão de `blobfish.evolution.*`) + `graph-api-base-url` (não é
      segredo, default `https://graph.facebook.com/v21.0`). Ainda sem
      nenhum client usando isso — preparação pro próximo item —
      `feature/meta-app-config`.
- [x] `MetaGraphClient` (porta + implementação real via `RestClient`,
      fake nos testes, mesmo padrão de `EvolutionClient`):
      `exchangeCodeForToken` (`GET /oauth/access_token`) troca o
      `code` do Embedded Signup por um token de negócio;
      `subscribeApp` (`POST /{wabaId}/subscribed_apps`) assina este
      app na WABA do cliente. **Achado que muda o item seguinte**:
      `phone_number_id`/`waba_id` não são descobertos via Graph API —
      o SDK JS do Embedded Signup já devolve os dois pro frontend no
      evento `WA_EMBEDDED_SIGNUP`, que precisa repassá-los pro backend
      junto com o `code` (não é um discovery do lado do Blobfish).
      **Nota de verificação (confirmada em `feature/meta-api-verification`)**:
      os dois endpoints foram conferidos contra a doc oficial da Meta
      ("Onboarding business customers as a Tech Provider") — método,
      parâmetros (`client_id`/`client_secret`/`code`) e header
      (`Authorization: Bearer`) batem exatamente com o implementado.
      Única divergência remanescente entre fontes: o TTL exato do
      `code` (a doc oficial não afirma um número) — irrelevante pro
      código, a troca é feita assim que o backend recebe o `code` —
      `feature/meta-graph-client`.
- [x] Persistir credenciais WhatsApp Cloud por agente: colunas novas
      em `agents` (`V6`) — `whatsapp_phone_number_id`/`whatsapp_waba_id`
      (identificadores, não são segredo) e
      `whatsapp_access_token`/`whatsapp_verify_token` (cifrados em
      repouso, mesmo padrão de `evolution_api_key`).
      `Agent.connectWhatsAppCloudChannel(...)`, testado contra Postgres
      real (round-trip cifrado) — `feature/agent-whatsapp-credentials`.
- [x] `POST /v1/agents/{id}/channels/whatsapp-cloud` recebe `code` +
      `phone_number_id` + `waba_id` do frontend (os dois últimos já
      vêm do evento `WA_EMBEDDED_SIGNUP` do SDK JS — ver item
      anterior) e completa a troca: `WhatsAppChannelService.connectChannel`
      troca o `code` por um token, assina o app na WABA, gera um
      `verifyToken` próprio (mesmo padrão de `webhookSecret`) e guarda
      tudo no agente. Guard-rails: `422` pra agente não provisionado,
      `409` pra número já conectado. **Ainda não liga o canal do lado
      da Bailey** — item seguinte, reaproveita
      `BaileyProvisioner#reconfigure` como o Evolution —
      `feature/agent-whatsapp-embedded-signup`.
- [x] Reconfigura o agente com as credenciais: `Agent.whatsAppChannelEnabled`
      (coluna nova `V7`). `WhatsAppChannelService.connectChannel`
      reaproveita `BaileyProvisioner#reconfigure` (mesma mecânica do
      Evolution — env `WHATSAPP_ENABLED`/`WHATSAPP_PHONE_NUMBER_ID`/
      `WHATSAPP_WABA_ID`/`WHATSAPP_ACCESS_TOKEN`/`WHATSAPP_VERIFY_TOKEN`
      + remonta o `bot.yml`) e habilita o canal no mesmo fluxo que
      guarda as credenciais — diferente do Evolution, o Embedded
      Signup já conclui de forma síncrona, não precisa de endpoint de
      polling separado — `feature/agent-whatsapp-channel-enable`.

- [x] **Teste de ponta a ponta — escopo decidido: "real até onde dá,
      fake no canal"** (mesmo tratamento do M2, confirmado via
      `AskUserQuestion`). `BaileyEndToEndProvisioningTest` ganhou um
      segundo método contra a imagem **real** da Bailey: prova
      `BaileyProvisioner#reconfigure` de verdade (container `app`
      recriado na mesma porta, `postgres` intocado, env de canal
      mesclado preservando as chaves de IA, `/actuator/health`
      saudável depois do restart). **Limitação deliberada**:
      Evolution/Meta em si continuam fake — exigem um número de
      WhatsApp de teste pareável e uma conta Meta verificada, que não
      existem neste ambiente; a chamada HTTP em si já é provada por
      `RestClientEvolutionClient`/`RestClientMetaGraphClient` (servidor
      fake) e a orquestração de negócio pelos fakes em
      `EvolutionChannelControllerTest`/`WhatsAppChannelControllerTest`
      — `feature/m3-end-to-end-test`.

**M3 completo.** `mvn verify` passando (78 testes).

## Pré-requisitos do frontend (fora dos marcos M1–M3)

`blobfish-frontend` (SPA separada, AGENTS.md) vai consumir esta API de
outra origem — dois gaps identificados ao planejar isso que bloqueiam
"fazer tudo pela interface", nenhum dos dois faz parte do desenho
original de M1-M3:

- [x] **Cadastro self-service**: `POST /v1/auth/register` cria um
      `Tenant` + o primeiro `User` (`Role.OPERATOR`) e já devolve um
      JWT (mesmo formato do login, auto-login após cadastrar). `409`
      se o email já existir, `400` por validação (`tenant_name`/`email`/
      `password` mínimo 8 caracteres). **Sem controle de abuso de
      propósito** (sem billing/verificação ainda, AGENTS.md "não
      antecipar") — qualquer um pode criar um tenant, mesma situação
      de hoje via SQL manual, só que exposta pela API —
      `feature/auth-self-service-signup`.
- [x] **CORS configurável**: `CorsProperties` (`blobfish.cors.allowed-origins`,
      lista separada por vírgula, **sem default de propósito** — nenhuma
      origem é permitida até ser configurada explicitamente, mesmo
      padrão de segredo/segurança já usado em `jwt-secret`/`evolution.*`)
      + `CorsConfigurationSource` wireado no `SecurityFilterChain`. Preflight
      (`OPTIONS`) liberado antes do catch-all `.anyRequest().authenticated()`
      — senão o browser nunca chega a mandar a chamada real. Env var
      `BLOBFISH_CORS_ALLOWED_ORIGINS` documentada em `docker/.env.example`
      — `feature/cors-configuration`.
- [x] **`provisioned` exposto em `AgentResponse`**: gap encontrado ao
      implementar o F2 do `blobfish-frontend` ("lista de agentes...
      tipo: registrado vs. provisionado") — o campo já existia em
      `Agent.provisioned()` (coluna da M2) mas nunca tinha sido
      exposto na API, só usado internamente (`deprovision` no
      `DELETE`). Adicionado ao record `AgentResponse` + `.from()`,
      sem migração nenhuma (coluna já existia) —
      `feature/agent-response-provisioned`.
- [x] **`whatsapp_channel_enabled` exposto em `AgentResponse`**: gap
      encontrado ao implementar o F5 do `blobfish-frontend` (canal
      WhatsApp Cloud) — diferente do Evolution (que tem `GET
      /v1/agents/{id}/channels/evolution` pra status), o
      `WhatsAppChannelController` só tem `POST`, sem jeito nenhum de
      consultar depois se o canal já está conectado. Em vez de criar
      um endpoint novo só pra isso, expôs o campo que já existia em
      `Agent.whatsAppChannelEnabled()` direto em `AgentResponse` — o
      painel já carrega o agente numa chamada só, não precisa de mais
      uma. Sem migração — `feature/agent-response-whatsapp-channel-enabled`.

**Pré-requisitos do frontend completos.** `mvn verify` passando (85
testes). Próximo passo é o `blobfish-frontend` em si — ver nota de
ambiente local (Evolution via `bailey/docker/docker-compose.evolution.yml`,
Blobfish rodando fora de container pra `BaileyProvisioner` acessar o
Docker do host) combinada numa conversa, não neste repositório.

## Histórico

| Data | Branch | O que mudou |
|---|---|---|
| 2026-12-07 | `docs/evolution-meta-env-vars` | Gap encontrado testando a stack local containerizada: `BLOBFISH_EVOLUTION_BASE_URL`/`BLOBFISH_EVOLUTION_GLOBAL_API_KEY` (M3, canal Evolution) e `BLOBFISH_META_APP_ID`/`BLOBFISH_META_APP_SECRET`/`BLOBFISH_META_GRAPH_API_BASE_URL` (M3, WhatsApp Cloud API) existem em `application.yml` desde que essas features foram implementadas, mas nunca foram documentadas em `docker/.env.example` nem repassadas pro container `app` em `docker/docker-compose.yml` — ou seja, essas duas integrações nunca funcionaram rodando o Blobfish via esse compose, só setando as variáveis na mão fora dele. Adicionadas nos dois arquivos, mesmo padrão de comentário dos blocos vizinhos (segredo de infra do próprio Blobfish, não por tenant). Sem mudança de código/teste — só documentação/config. `docker compose config` validado contra `.env.example`. |
| 2026-12-07 | `fix/error-dispatch-bypasses-auth` | Bug encontrado testando a stack local containerizada (Bailey + blobfish-api nativo + blobfish-frontend) de ponta a ponta via curl, fora do roadmap: o forward interno do Spring Boot pra `/error` (`BasicErrorController`), usado tanto pra erros de validação (400) quanto pra exceções não mapeadas (500), é uma requisição nova que passa de novo pelo filtro de segurança — sem `/error` no `permitAll`, o `anyRequest().authenticated()` barrava essa requisição interna e **qualquer erro virava 401** antes do status/corpo real chegar no cliente. No frontend isso disparava o logout automático de sessão expirada (F6) pra erros que não tinham nada a ver com autenticação — reproduzido tentando conectar um canal Evolution sem `BLOBFISH_EVOLUTION_BASE_URL` configurada (erro real seria 500, virou 401). Os 85 testes existentes (`MockMvc`, `webEnvironment=MOCK`) nunca pegaram isso porque MockMvc não executa esse forward de verdade — só um `@SpringBootTest(webEnvironment=RANDOM_PORT)` com uma chamada HTTP de verdade (`ErrorDispatchSecurityTest`, `HttpClient` puro do JDK) reproduz o bug. Teste confirmado falhando (400 esperado, 401 recebido) antes do fix, passando depois. `mvn verify` passando (86 testes, 1 novo). |
| 2026-12-06 | `feature/cors-configuration` | Segundo e último pré-requisito do frontend — **pré-requisitos completos**. `CorsProperties` + `CorsConfigurationSource` no `SecurityFilterChain`, preflight liberado antes do catch-all de autenticação. Sem `BLOBFISH_CORS_ALLOWED_ORIGINS` configurada, nenhuma origem é permitida (seguro por padrão). `mvn verify` passando (85 testes). |
| 2026-12-07 | `feature/agent-response-provisioned` | Gap encontrado ao implementar o F2 do `blobfish-frontend`: `AgentResponse` ganha o campo `provisioned` (já existia em `Agent.provisioned()`, coluna da M2, só nunca tinha sido exposto na API). Sem migração — só o record e o `.from()`. Dois testes existentes em `AgentControllerTest` ganharam a asserção (`false` no registro manual, `true` no provisionamento automatizado) em vez de um teste novo — mesmo cenário, só verificando um campo que já estava sendo exercitado. `mvn verify` passando (85 testes, nenhum teste novo). |
| 2026-12-07 | `feature/agent-response-whatsapp-channel-enabled` | Gap encontrado ao implementar o F5 do `blobfish-frontend` (canal WhatsApp Cloud): diferente do Evolution, o `WhatsAppChannelController` não tem `GET` nenhum — `AgentResponse` ganha `whatsapp_channel_enabled` (já existia em `Agent.whatsAppChannelEnabled()`) em vez de criar um endpoint de status só pra isso. Sem migração. Duas asserções a mais em testes existentes (`false` por padrão em `AgentControllerTest`, `true` depois de conectar em `WhatsAppChannelControllerTest`, via um `GET` novo no fim do teste que já conectava o canal) em vez de testes novos. `mvn verify` passando (85 testes, nenhum teste novo). |
| 2026-12-06 | `feature/auth-self-service-signup` | Primeiro pré-requisito do frontend: `POST /v1/auth/register` cria um `Tenant` + o primeiro `User` (`OPERATOR`) e devolve um JWT já logado. `409` pra email duplicado, `400` por validação. Resolve o bloqueio de "não tinha nenhum jeito de criar o primeiro usuário pela API". `mvn verify` passando (82 testes). |
| 2026-12-06 | `feature/meta-api-verification` | Resolve a pendência de maior risco apontada no resumo do M3: busca na documentação oficial da Meta confirma que os endpoints do `MetaGraphClient` (`GET /oauth/access_token`, `POST /{wabaId}/subscribed_apps`) estavam corretos desde a implementação original — método, parâmetros e header de autenticação batem exatamente. Nenhuma mudança funcional, só atualização das notas de código/checklist que diziam "não confirmado". `mvn verify` passando (78 testes). |
| 2026-12-05 | `feature/m3-end-to-end-test` | Último item do M3 — **M3 completo**. Escopo decidido via `AskUserQuestion`: "real até onde dá, fake no canal" (mesmo tratamento do M2). `BaileyEndToEndProvisioningTest` ganhou um segundo método provando `BaileyProvisioner#reconfigure` contra a imagem real da Bailey (container `app` recriado na mesma porta, `postgres` intocado, env de canal mesclado preservando as chaves de IA, health real depois do restart). Evolution/Meta em si continuam fake (sem número de WhatsApp de teste nem conta Meta verificada pareável neste ambiente) — já cobertos por `RestClientEvolutionClient`/`RestClientMetaGraphClient` (servidor fake) e pelos fakes de orquestração nos controller tests. `mvn verify` passando (78 testes). |
| 2026-12-05 | `feature/agent-whatsapp-channel-enable` | Quinto e último item de implementação da seção WhatsApp Cloud API do M3 — **itens de implementação do M3 completos** (resta só o teste de ponta a ponta, escopo a decidir). `Agent.whatsAppChannelEnabled` (`V7`); `WhatsAppChannelService.connectChannel` reconfigura o container `app` com as credenciais WhatsApp Cloud (`BaileyProvisioner#reconfigure`, mesma mecânica do Evolution) e habilita o canal no mesmo fluxo síncrono do Embedded Signup — sem precisar de um endpoint de polling separado como o Evolution. `mvn verify` passando (77 testes). |
| 2026-12-05 | `feature/agent-whatsapp-embedded-signup` | Quarto item da seção WhatsApp Cloud API do M3: `POST /v1/agents/{id}/channels/whatsapp-cloud` completa o Embedded Signup — troca o `code` por um token (`MetaGraphClient`), assina o app na WABA, gera um `verifyToken` próprio e guarda tudo no agente. Guard-rails: `422`/`409` mesmo padrão do Evolution. Ainda não liga o canal do lado da Bailey (próximo item). `mvn verify` passando (75 testes). |
| 2026-12-05 | `feature/agent-whatsapp-credentials` | Terceiro item da seção WhatsApp Cloud API do M3: `Agent` ganha `whatsAppPhoneNumberId`/`whatsAppWabaId`/`whatsAppAccessToken`/`whatsAppVerifyToken` (colunas novas `V6`, os dois últimos cifrados). `mvn verify` passando (69 testes). |
| 2026-12-05 | `feature/meta-graph-client` | Segundo item da seção WhatsApp Cloud API do M3: `MetaGraphClient` troca o `code` do Embedded Signup por um token (`GET /oauth/access_token`) e assina o app na WABA do cliente (`POST /{wabaId}/subscribed_apps`). Achado que corrigiu o escopo do item seguinte: `phone_number_id`/`waba_id` vêm do frontend (evento `WA_EMBEDDED_SIGNUP` do SDK JS), não são descobertos pelo backend via Graph API — ajustei a redação dos dois próximos itens pra refletir isso. Limitação deliberada: endpoints não confirmados 100% contra a doc oficial (busca inconclusiva) — seguem o padrão amplamente documentado do fluxo de Tech Provider, mas precisam ser conferidos contra uma conta/app real antes de produção. `mvn verify` passando (68 testes). |
| 2026-12-05 | `feature/meta-app-config` | Primeiro item da seção WhatsApp Cloud API do M3: `MetaProperties` (App ID/App Secret do app Meta do próprio Blobfish, sem default — mesmo padrão de `blobfish.evolution.*`) + URL base da Graph API (default `v21.0`, não é segredo). Preparação pro `MetaGraphClient` (item seguinte) — ainda sem nenhum client usando essa config. `mvn verify` passando (65 testes). |
| 2026-12-05 | `feature/agent-evolution-deprovision` | Sexto e último item da seção Evolution do M3 — **Evolution completo**. `EvolutionClient.deleteInstance` (`DELETE /instance/delete/{nome}`, endpoint confirmado contra a documentação oficial antes de implementar). Novo `DELETE /v1/agents/{id}/channels/evolution` desconecta o canal (remove a instance best-effort, volta o agente a "nunca pareado"); `AgentService.deleteForTenant` também remove a instance ao deletar o agente, mesmo espírito best-effort já usado pro webhook/container. Limitação deliberada: desconectar não desfaz a reconfiguração da Bailey (container mantém o env antigo até um novo pareamento). `mvn verify` passando (65 testes). |
| 2026-12-05 | `feature/agent-evolution-pairing-complete` | Quinto item do M3: `GET /v1/agents/{id}/channels/evolution` consulta o status do pareamento e, na primeira vez que vê `OPEN`, reconfigura o container `app` com as credenciais da instance e habilita o canal (`Agent.evolutionChannelEnabled`, `V5`) — chamadas seguintes não recriam o container. Resolveu a pendência deixada no item anterior redesenhando `BaileyProvisioner.reconfigure()`: em vez de exigir a mesma `dbPassword` do provisionamento original de volta, recupera-a do ambiente do container antigo (`docker inspect`) e mescla o env novo com o antigo, preservando chaves de IA e bootstrap key que antes eram perdidas a cada reconfiguração. `mvn verify` passando (60 testes). |
| 2026-12-05 | `feature/agent-evolution-pairing-start` | Quarto item do M3: `POST /v1/agents/{id}/channels/evolution` cria a `instance` na Evolution e guarda a credencial no agente. Guard-rails: `422` pra agente não provisionado, `409` pra instance já criada. Resposta nunca expõe a api key da instance. `mvn verify` passando (55 testes). |
| 2026-12-05 | `feature/bailey-provisioner-reconfigure` | Terceiro item do M3: `BaileyProvisioner.reconfigure()` recria só o container `app` (env/volumes novos), mantendo `postgres` e a porta do host intactos. Achou uma tensão com decisão anterior do M2 (`dbPassword` não persistida) — documentado como pendência explícita pro próximo item que de fato chama `reconfigure()`. Testado contra o Docker real. `mvn verify` passando (50 testes). |
| 2026-12-05 | `feature/agent-evolution-credentials` | Segundo item do M3: `Agent` ganha `evolutionInstanceName`/`evolutionApiKey` (coluna nova `V4`, cifrada). `ApiKeyBaileyConverter` renomeado pra `EncryptedStringConverter` e reaproveitado (lógica já era genérica) em vez de duplicar a classe pra um segundo campo. `mvn verify` passando (48 testes). |
| 2026-12-05 | `feature/evolution-client` | Primeiro item do M3: `EvolutionClient` cria uma `instance` no servidor Evolution compartilhado (ADR 0002) e checa o status de pareamento. Shape da resposta conferido contra a documentação oficial da Evolution antes de implementar. `mvn verify` passando (46 testes). |
| 2026-12-05 | `feature/agent-deprovision-on-delete` | Sétimo e último item do M2 — **M2 completo**. `Agent.provisioned` (`V3`) distingue agente provisionado de registrado; `DELETE /v1/agents/{id}` também derruba o container quando aplicável. Teste de ponta a ponta sobe a imagem real da Bailey via Docker de verdade (prova Flyway/BotBootstrap/config-por-volume/health real) — no processo, achou e corrigiu um bug real no `DockerCliBaileyProvisioner` (DB_URL por nome de container dependia do DNS embutido do Docker, que tem um bug conhecido neste ambiente Docker Desktop+WSL2; trocado por IP direto via `docker inspect`). Limitação deliberada: smoke test real e entrega de webhook não exercitados de ponta a ponta (sem credenciais de IA reais neste ambiente) — continuam cobertos por fakes em `AgentControllerTest`. `mvn verify` passando (43 testes). |
| 2026-12-05 | `feature/agent-provisioning-smoke-test` | Sexto item do M2: `BaileySmokeTester` manda um `POST /v1/messages` sintético pós-assinatura, provando processamento de ponta a ponta (não só que o processo subiu). Decisão deliberada: falha do smoke test marca o agente como `FAILED` em vez de desprovisionar — diferente das etapas anteriores, a instância já existe e já está assinada nesse ponto. `mvn verify` passando (41 testes). |
| 2026-12-05 | `feature/agent-provisioned-creation` | Quinto item do M2: `POST /v1/agents` ganha o modo provisionar no mesmo endpoint, decidido pela forma do payload. `AgentService.createProvisioned` junta provisioner + config template + credenciais + health check num fluxo real, com rollback automático em falha. `BaileyHealthChecker` extraído como interface (`HttpBaileyHealthChecker` real) pra ter fake nos testes de orquestração. `mvn verify` passando (41 testes). |
| 2026-12-05 | `feature/bailey-provisioning-healthcheck` | Quarto item do M2: `BaileyHealthChecker` faz polling de `/actuator/health` até responder 200, mesmo contrato do healthcheck do `docker-compose.yml` da Bailey, checado do host. Testado contra um `HttpServer` do JDK (Docker-agnóstica de propósito), não a imagem real — essa prova fica pro teste de ponta a ponta. `mvn verify` passando (36 testes). |
| 2026-12-05 | `feature/bailey-instance-credentials` | Terceiro item do M2: `ProvisioningCredentialsGenerator` gera `BAILEY_SECURITY_BOOTSTRAP_API_KEY` forte e `DB_PASSWORD` interno, repassa as chaves de IA do tenant (BYOK) sem guardá-las além do necessário. Falha claro (`MissingTenantAiKeysException`) antes de provisionar se faltar alguma chave. `mvn verify` passando (32 testes). |
| 2026-12-05 | `feature/bailey-agent-config-template` | Segundo item do M2: `BotConfigYaml`/`AgentConfigFileGenerator` geram o fragmento `bailey.bot` por agente (prompt mínimo padrão quando omitido) e o `BaileyProvisioner` ganhou `volumeMounts` pra montá-lo via `SPRING_CONFIG_ADDITIONAL_LOCATION`. Provado de ponta a ponta contra o Docker real. `mvn verify` passando (28 testes). |
| 2026-12-05 | `feature/bailey-docker-provisioner` | Primeiro item de implementação do M2: `BaileyProvisioner` sobe/derruba uma instância Bailey (postgres + app) isolada numa network Docker própria, via CLI do `docker` (não `docker-java` — evita o mesmo problema de compatibilidade já documentado nesta máquina). Rollback automático em falha. Ainda não sabe nada sobre credenciais de negócio — só repassa env vars arbitrárias (`ProvisioningRequest.appEnvironment`), que é responsabilidade do próximo item. Testado contra o Docker real desta máquina. `mvn verify` passando (20 testes). |
| 2026-12-05 | develop (sem branch — só doc) | Bailey implementou `DELETE /v1/webhooks/subscriptions/{id}` (commit `fd1f539`, merge `e5b49a4`), fechando o gap deixado em aberto na entrada anterior. Conferido contra o que o `RestClientBaileyClient` do Blobfish já chamava — contrato idêntico, nenhuma mudança de código necessária aqui. `DELETE /v1/agents/{id}` agora cancela a assinatura de ponta a ponta. |
| 2026-12-05 | `feature/agent-webhook-unsubscribe-on-delete` | Ao remover um agente, o Blobfish agora tenta cancelar a assinatura do webhook na Bailey (guarda o `subscription_id` desde a criação, coluna nova `V2__agents_webhook_subscription_id.sql`). Best-effort: falha ao cancelar não bloqueia a remoção local. Resolve a dívida deixada no M1 do lado do Blobfish — o lado da Bailey (o endpoint `DELETE` em si) continua pendente, ver item acima e resumo entregue à parte. `mvn verify` passando (16 testes). |
| 2026-12-04 | master | M1 completo: infraestrutura base, tenants/usuários/login JWT, isolamento por tenant, CRUD de agentes + `BaileyClient`, ingestão de eventos com HMAC + idempotência, métricas por agente/tenant, CI. `mvn verify` passando (15 testes). Gap conhecido: `DELETE /v1/agents/{id}` não cancela a assinatura na Bailey (ver nota na seção Agentes). |
| — | — | (Entrada anterior, pré-M1): só `AGENTS.md` e docs de arquitetura criados até aqui. |
