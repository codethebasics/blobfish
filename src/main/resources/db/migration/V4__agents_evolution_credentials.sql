-- Canal Evolution (WhatsApp self-hosted, M3) por agente - nulos
-- enquanto o agente nao tiver esse canal pareado. evolution_api_key
-- cifrada em repouso, mesmo padrao de api_key_bailey
-- (EncryptedStringConverter).
alter table agents add column evolution_instance_name varchar(255);
alter table agents add column evolution_api_key varchar(255);
