-- AI daily-calorie recommendation for new users, who have no API key of their own yet.
-- The shared key lives in ai_config, which only the recommend-calories Edge Function (service_role) can read:
-- RLS is on with no policies and the client roles have no grants, so the key never reaches the app.
-- Safe to re-run.

-- Inputs for the Mifflin-St Jeor estimate. Nullable: existing accounts have not entered them.
alter table public.profiles
  add column if not exists sex text check (sex in ('Male', 'Female')),
  add column if not exists age int check (age between 10 and 120);

create table if not exists public.ai_config (
  id smallint primary key default 1 check (id = 1),
  provider text not null default 'Gemini',
  endpoint text not null default 'https://generativelanguage.googleapis.com/v1beta/openai',
  model text not null default '',
  api_key text not null default '',
  updated_at timestamptz not null default now()
);
alter table public.ai_config enable row level security;
revoke all on public.ai_config from anon, authenticated;
grant select, insert, update, delete on public.ai_config to service_role;
insert into public.ai_config (id) values (1) on conflict (id) do nothing;

-- One row per server-side AI call, for the per-user daily limit.
create table if not exists public.ai_calls (
  id bigserial primary key,
  user_id uuid not null references auth.users (id) on delete cascade,
  feature text not null,
  created_at timestamptz not null default now()
);
create index if not exists ai_calls_user_created on public.ai_calls (user_id, created_at);
alter table public.ai_calls enable row level security;
revoke all on public.ai_calls from anon, authenticated;
grant select, insert, delete on public.ai_calls to service_role;
grant usage, select on sequence public.ai_calls_id_seq to service_role;
