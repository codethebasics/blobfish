# 0001 — Chaves de IA (Anthropic/OpenAI) por instância são BYOK, não um pool do Blobfish

- **Status:** Aceita
- **Data:** 2026-12-05
- **Contexto:** M2 (provisionamento automatizado) exige decidir de
  onde vêm `ANTHROPIC_API_KEY`/`OPENAI_API_KEY` de cada instância
  Bailey nova — bloqueava o item "Geração de credenciais da
  instância" do checklist.

## Contexto

Cada instância Bailey provisionada precisa de uma chave da Anthropic e
uma da OpenAI pra funcionar (`bailey/docs/PROVISIONING_RUNBOOK.md`,
pré-requisitos — a da OpenAI também autentica embeddings da KB e
transcrição de áudio, não só o fallback de LLM). Havia duas opções:

1. **Blobfish absorve o custo**: um pool de chaves próprio, usado por
   todas as instâncias provisionadas. Simplicidade pro cliente final
   (não precisa ter conta em nenhum provedor de IA), mas expõe o
   Blobfish a custo variável e risco de abuso sem nenhum limite de uso
   — hoje não existe billing, cota por tenant, nem rate limit de
   consumo de LLM no Blobfish.
2. **BYOK (bring your own key)**: cada tenant informa suas próprias
   chaves ao criar um agente provisionado. Sem custo variável pro
   Blobfish, mas exige que o tenant tenha conta nos dois provedores.

## Decisão

**BYOK.** Cada tenant fornece `anthropic_api_key`/`openai_api_key`
próprias ao criar um agente via provisionamento automatizado — mesmo
padrão já usado pra `api_key_bailey` em M1 (campo cifrado em repouso,
nunca em texto no banco ou no repositório).

## Motivo

- **Zero exposição de custo variável sem billing.** Um pool
  compartilhado sem medição de uso por tenant é um convite a abuso
  (descuidado ou deliberado) — construir isso com segurança exigiria
  métricas de consumo, cota por tenant e provavelmente um plano
  pago antes de sequer provisionar o primeiro agente automatizado.
  Nenhuma dessas peças existe hoje.
- **BYOK não é fricção nova pro cliente, é a mesma fricção
  redirecionada.** O fluxo manual (`PROVISIONING_RUNBOOK.md`) já
  exige que alguém tenha essas duas chaves em mãos pra preencher o
  `.env` da instância. BYOK move esse "alguém" de quem opera
  manualmente pra o próprio tenant, preenchendo um campo no painel —
  não aumenta a complexidade do produto, só muda quem a absorve.
- **Decisão reversível, não arquitetural.** O provisionador de
  containers (`BaileyProvisioner`, item de implementação do M2) só
  recebe os valores das duas chaves como parâmetro pra injetar como
  variável de ambiente do container — de onde elas vêm é irrelevante
  pra essa peça. Nada impede adicionar, no futuro, um pool de chaves
  do Blobfish como alternativa/tier pago, como um marco novo e
  deliberado, quando houver billing e limite de uso — não como
  consequência não planejada desta escolha.

## Consequências

- O formulário de criação de agente provisionado (M2, item
  `feature/agent-provisioned-creation`) ganha dois campos novos:
  `anthropic_api_key`/`openai_api_key`, cifrados em repouso (mesmo
  `AttributeConverter` já usado pra `api_key_bailey`,
  `ApiKeyBaileyConverter` ou um genérico equivalente).
- Sem essas duas chaves preenchidas, a criação de um agente
  provisionado falha com erro claro antes de gastar um container —
  não existe fallback silencioso pra nenhum valor padrão.
- Se um pool de chaves do Blobfish for adicionado no futuro
  (tier pago), isso exige billing/medição de uso por tenant como
  pré-requisito — não implementar essa parte adiantado "só por
  garantia".
