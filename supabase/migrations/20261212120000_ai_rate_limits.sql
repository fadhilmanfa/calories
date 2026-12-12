-- Rate limits for the shared AI key, editable in ai_config without a redeploy, plus a result cache.
-- ai_claim_call checks and records a call in one transaction, so parallel requests can't slip past the limits.
-- Safe to re-run.

alter table public.ai_config
  add column if not exists per_user_daily_limit int not null default 5 check (per_user_daily_limit >= 0),
  add column if not exists global_daily_limit int not null default 300 check (global_daily_limit >= 0),
  add column if not exists cooldown_seconds int not null default 10 check (cooldown_seconds >= 0);

-- Same input always gives the same answer, so a stored result is reused instead of spending another call.
alter table public.ai_calls
  add column if not exists input_hash text,
  add column if not exists result jsonb;
create index if not exists ai_calls_feature_hash on public.ai_calls (feature, input_hash) where result is not null;
create index if not exists ai_calls_feature_created on public.ai_calls (feature, created_at);

-- Returns {"status": "ok", "call_id": n} or {"status": "cooldown" | "user_limit" | "global_limit", "retry_after_seconds": n}.
-- Windows are rolling 24 hours. Only service_role (the Edge Function) may call it.
create or replace function public.ai_claim_call(p_user uuid, p_feature text, p_input_hash text)
returns jsonb
language plpgsql
security invoker
set search_path = ''
as $$
declare
  cfg record;
  since timestamptz := now() - interval '24 hours';
  last_call timestamptz;
  user_count int;
  global_count int;
  oldest timestamptz;
  new_id bigint;
begin
  -- One claim per feature at a time: the counts below can't change between the check and the insert.
  perform pg_advisory_xact_lock(hashtext('ai_claim_call:' || p_feature));

  select per_user_daily_limit, global_daily_limit, cooldown_seconds into cfg from public.ai_config where id = 1;

  select max(created_at) into last_call from public.ai_calls where user_id = p_user and feature = p_feature;
  if last_call is not null and last_call > now() - make_interval(secs => cfg.cooldown_seconds) then
    return jsonb_build_object('status', 'cooldown',
      'retry_after_seconds', ceil(extract(epoch from last_call + make_interval(secs => cfg.cooldown_seconds) - now()))::int);
  end if;

  select count(*), min(created_at) into user_count, oldest
    from public.ai_calls where user_id = p_user and feature = p_feature and created_at > since;
  if user_count >= cfg.per_user_daily_limit then
    return jsonb_build_object('status', 'user_limit',
      'retry_after_seconds', greatest(ceil(extract(epoch from oldest + interval '24 hours' - now()))::int, 1));
  end if;

  select count(*), min(created_at) into global_count, oldest
    from public.ai_calls where feature = p_feature and created_at > since;
  if global_count >= cfg.global_daily_limit then
    return jsonb_build_object('status', 'global_limit',
      'retry_after_seconds', greatest(ceil(extract(epoch from oldest + interval '24 hours' - now()))::int, 1));
  end if;

  insert into public.ai_calls (user_id, feature, input_hash) values (p_user, p_feature, p_input_hash)
    returning id into new_id;
  return jsonb_build_object('status', 'ok', 'call_id', new_id, 'cooldown_seconds', cfg.cooldown_seconds);
end;
$$;

revoke all on function public.ai_claim_call(uuid, text, text) from public, anon, authenticated;
grant execute on function public.ai_claim_call(uuid, text, text) to service_role;
grant update on public.ai_calls to service_role;
