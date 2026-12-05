-- Guarda o id da assinatura de webhook que a Bailey devolveu no POST
-- /v1/webhooks/subscriptions (ARCHITECTURE.md secao 4) - sem isso nao
-- ha como pedir o cancelamento dela mais tarde (DELETE /v1/agents/{id}).
-- Nullable: agentes criados antes desta migracao nao tem o valor, e a
-- Bailey ainda nao expoe o endpoint de cancelamento (IMPLEMENTATION_CHECKLIST.md).
alter table agents add column bailey_webhook_subscription_id varchar(255);
