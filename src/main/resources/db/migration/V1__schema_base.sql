-- Esquema base do Blobfish (ARCHITECTURE.md secoes 3-5).
create table tenants (
    id uuid primary key default gen_random_uuid(),
    name varchar(255) not null,
    created_at timestamptz not null default now()
);

create table users (
    id uuid primary key default gen_random_uuid(),
    tenant_id uuid not null references tenants(id),
    email varchar(255) not null unique,
    password_hash varchar(255) not null,
    role varchar(50) not null,
    created_at timestamptz not null default now()
);

create table agents (
    id uuid primary key default gen_random_uuid(),
    tenant_id uuid not null references tenants(id),
    name varchar(255) not null,
    base_url varchar(255) not null,
    api_key_bailey varchar(255) not null,
    webhook_secret varchar(255) not null,
    status varchar(50) not null default 'pending',
    created_at timestamptz not null default now()
);

create table activities (
    id uuid primary key default gen_random_uuid(),
    agent_id uuid not null references agents(id),
    event_id varchar(255) not null,
    type varchar(100) not null,
    payload jsonb not null,
    occurred_at timestamptz not null,
    created_at timestamptz not null default now(),
    constraint activities_agent_event_unique unique (agent_id, event_id)
);

create index activities_agent_type_idx on activities (agent_id, type, occurred_at);
