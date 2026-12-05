-- Distingue um agente provisionado pelo Blobfish (container proprio,
-- M2) de um registrado manualmente apontando pra uma Bailey ja
-- existente (M1) - sem isso, DELETE /v1/agents/{id} nao sabe se deve
-- tambem derrubar containers (IMPLEMENTATION_CHECKLIST.md).
alter table agents add column provisioned boolean not null default false;
