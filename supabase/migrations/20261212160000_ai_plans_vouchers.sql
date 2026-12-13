-- Three AI plans: Pro (subscription or voucher), Free (credits earned from rewarded ads) and BYOK.
-- profiles.ai_plan is only the user's choice. Whether Pro is active and how many credits are left
-- live in tables only service_role (or security definer functions below) can write.
-- Safe to re-run.

alter table public.profiles
  add column if not exists ai_plan text check (ai_plan in ('pro', 'free', 'byok'));

-- Limits for the ai-proxy Edge Function; recommend-calories keeps its own limits above.
alter table public.ai_config
  add column if not exists server_model text not null default '',
  add column if not exists pro_daily_limit int not null default 50 check (pro_daily_limit >= 0),
  add column if not exists free_daily_ad_limit int not null default 5 check (free_daily_ad_limit >= 0),
  add column if not exists proxy_global_daily_limit int not null default 2000 check (proxy_global_daily_limit >= 0);

-- Set when a Free call spent a credit, so a failed provider call can give it back.
alter table public.ai_calls
  add column if not exists credit_used boolean not null default false;

-- Google Play subscriptions, written by verify-subscription / play-rtdn.
create table if not exists public.subscriptions (
  user_id uuid primary key references auth.users (id) on delete cascade,
  product_id text not null,
  purchase_token text not null unique,
  status text not null check (status in ('active', 'grace', 'on_hold', 'paused', 'canceled', 'expired')),
  expires_at timestamptz not null,
  updated_at timestamptz not null default now()
);
alter table public.subscriptions enable row level security;
revoke all on public.subscriptions from anon, authenticated;
grant select on public.subscriptions to authenticated;
grant select, insert, update, delete on public.subscriptions to service_role;
drop policy if exists "subscriptions_select_own" on public.subscriptions;
create policy "subscriptions_select_own" on public.subscriptions
  for select to authenticated using ((select auth.uid()) = user_id);

-- Free plan scan credits.
create table if not exists public.ai_credits (
  user_id uuid primary key references auth.users (id) on delete cascade,
  balance int not null default 0 check (balance >= 0),
  updated_at timestamptz not null default now()
);
alter table public.ai_credits enable row level security;
revoke all on public.ai_credits from anon, authenticated;
grant select, insert, update, delete on public.ai_credits to service_role;

-- Vouchers grant Pro for duration_days. Added by an admin in SQL for now; clients can't read them.
create table if not exists public.vouchers (
  code text primary key check (code = upper(code) and length(code) between 4 and 40),
  duration_days int not null check (duration_days between 1 and 366),
  max_redemptions int check (max_redemptions > 0), -- null = unlimited
  redeemed_count int not null default 0,
  valid_until timestamptz,                          -- null = never expires
  active boolean not null default true,
  note text,
  created_at timestamptz not null default now()
);
alter table public.vouchers enable row level security;
revoke all on public.vouchers from anon, authenticated;
grant select, insert, update, delete on public.vouchers to service_role;

create table if not exists public.voucher_redemptions (
  voucher_code text not null references public.vouchers (code) on delete cascade,
  user_id uuid not null references auth.users (id) on delete cascade,
  redeemed_at timestamptz not null default now(),
  pro_until timestamptz not null,
  primary key (voucher_code, user_id)
);
create index if not exists voucher_redemptions_user on public.voucher_redemptions (user_id, pro_until);
alter table public.voucher_redemptions enable row level security;
revoke all on public.voucher_redemptions from anon, authenticated;
grant select, insert, update, delete on public.voucher_redemptions to service_role;

-- Failed redeem attempts, to slow down guessing codes.
create table if not exists public.voucher_attempts (
  id bigserial primary key,
  user_id uuid not null references auth.users (id) on delete cascade,
  created_at timestamptz not null default now()
);
create index if not exists voucher_attempts_user_created on public.voucher_attempts (user_id, created_at);
alter table public.voucher_attempts enable row level security;
revoke all on public.voucher_attempts from anon, authenticated;
grant select, insert, delete on public.voucher_attempts to service_role;

-- Pro end time from an active subscription or voucher; null when Pro isn't active.
create or replace function public.ai_pro_until(p_user uuid)
returns timestamptz
language sql
stable
security definer
set search_path = ''
as $$
  select nullif(greatest(
    coalesce((select expires_at from public.subscriptions
              where user_id = p_user and status in ('active', 'grace') and expires_at > now()), '-infinity'),
    coalesce((select max(pro_until) from public.voucher_redemptions
              where user_id = p_user and pro_until > now()), '-infinity')
  ), '-infinity'::timestamptz);
$$;
revoke all on function public.ai_pro_until(uuid) from public, anon, authenticated;
grant execute on function public.ai_pro_until(uuid) to service_role;

-- What the app shows in Profile → AI & scan. Only ever about the caller.
create or replace function public.ai_entitlement()
returns jsonb
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
  uid uuid := auth.uid();
  sub_until timestamptz;
  pro_until timestamptz;
  cfg record;
begin
  if uid is null then
    raise exception 'not signed in';
  end if;
  select pro_daily_limit, free_daily_ad_limit into cfg from public.ai_config where id = 1;
  select expires_at into sub_until from public.subscriptions
    where user_id = uid and status in ('active', 'grace') and expires_at > now();
  pro_until := public.ai_pro_until(uid);
  return jsonb_build_object(
    'plan', (select ai_plan from public.profiles where id = uid),
    'pro_active', pro_until is not null,
    'pro_source', case when pro_until is null then null
                       when sub_until is not null and sub_until >= pro_until then 'subscription'
                       else 'voucher' end,
    'pro_until', pro_until,
    'credits', coalesce((select balance from public.ai_credits where user_id = uid), 0),
    'used_today', (select count(*) from public.ai_calls
                   where user_id = uid and feature like 'proxy:%' and created_at > now() - interval '24 hours'),
    'pro_daily_limit', cfg.pro_daily_limit,
    'free_daily_ad_limit', cfg.free_daily_ad_limit
  );
end;
$$;
revoke all on function public.ai_entitlement() from public, anon;
grant execute on function public.ai_entitlement() to authenticated;

-- Returns {"status": "ok" | "invalid" | "expired" | "used_up" | "already_redeemed" | "too_many_attempts", "pro_until"?}.
create or replace function public.redeem_voucher(p_code text)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  uid uuid := auth.uid();
  v public.vouchers%rowtype;
  current_until timestamptz;
  new_until timestamptz;
begin
  if uid is null then
    raise exception 'not signed in';
  end if;
  if (select count(*) from public.voucher_attempts
      where user_id = uid and created_at > now() - interval '1 hour') >= 10 then
    return jsonb_build_object('status', 'too_many_attempts');
  end if;

  -- Row lock: two users redeeming the last slot can't both get it.
  select * into v from public.vouchers where code = upper(btrim(coalesce(p_code, ''))) for update;
  if not found or not v.active then
    insert into public.voucher_attempts (user_id) values (uid);
    return jsonb_build_object('status', 'invalid');
  end if;
  if v.valid_until is not null and v.valid_until <= now() then
    return jsonb_build_object('status', 'expired');
  end if;
  if exists (select 1 from public.voucher_redemptions where voucher_code = v.code and user_id = uid) then
    return jsonb_build_object('status', 'already_redeemed');
  end if;
  if v.max_redemptions is not null and v.redeemed_count >= v.max_redemptions then
    return jsonb_build_object('status', 'used_up');
  end if;

  -- A second voucher adds days instead of replacing what is left.
  current_until := public.ai_pro_until(uid);
  new_until := greatest(now(), coalesce(current_until, now())) + make_interval(days => v.duration_days);
  insert into public.voucher_redemptions (voucher_code, user_id, pro_until) values (v.code, uid, new_until);
  update public.vouchers set redeemed_count = redeemed_count + 1 where code = v.code;
  update public.profiles set ai_plan = 'pro' where id = uid;
  return jsonb_build_object('status', 'ok', 'pro_until', new_until);
end;
$$;
revoke all on function public.redeem_voucher(text) from public, anon;
grant execute on function public.redeem_voucher(text) to authenticated;

-- Claim for ai-proxy. Pro: rolling 24 h limit. Otherwise: spends one Free credit.
-- Returns {"status": "ok", "call_id", "plan"} or {"status": "pro_limit" | "no_credits" | "global_limit", ...}.
create or replace function public.ai_claim_server_call(p_user uuid, p_feature text)
returns jsonb
language plpgsql
security invoker
set search_path = ''
as $$
declare
  cfg record;
  since timestamptz := now() - interval '24 hours';
  user_count int;
  global_count int;
  oldest timestamptz;
  is_pro boolean;
  spent boolean := false;
  new_id bigint;
begin
  -- Per user: parallel calls from one account can't both pass the check.
  perform pg_advisory_xact_lock(hashtext('ai_claim_server_call:' || p_user::text));
  select pro_daily_limit, proxy_global_daily_limit into cfg from public.ai_config where id = 1;

  select count(*) into global_count from public.ai_calls where feature like 'proxy:%' and created_at > since;
  if global_count >= cfg.proxy_global_daily_limit then
    return jsonb_build_object('status', 'global_limit');
  end if;

  is_pro := public.ai_pro_until(p_user) is not null;
  if is_pro then
    select count(*), min(created_at) into user_count, oldest
      from public.ai_calls where user_id = p_user and feature like 'proxy:%' and created_at > since;
    if user_count >= cfg.pro_daily_limit then
      return jsonb_build_object('status', 'pro_limit',
        'retry_after_seconds', greatest(ceil(extract(epoch from oldest + interval '24 hours' - now()))::int, 1));
    end if;
  else
    update public.ai_credits set balance = balance - 1, updated_at = now()
      where user_id = p_user and balance > 0;
    if not found then
      return jsonb_build_object('status', 'no_credits');
    end if;
    spent := true;
  end if;

  insert into public.ai_calls (user_id, feature, credit_used) values (p_user, 'proxy:' || p_feature, spent)
    returning id into new_id;
  return jsonb_build_object('status', 'ok', 'call_id', new_id, 'plan', case when is_pro then 'pro' else 'free' end);
end;
$$;
revoke all on function public.ai_claim_server_call(uuid, text) from public, anon, authenticated;
grant execute on function public.ai_claim_server_call(uuid, text) to service_role;

-- A provider failure shouldn't cost the user: give the credit back and stop counting the call.
create or replace function public.ai_refund_server_call(p_call bigint)
returns void
language plpgsql
security invoker
set search_path = ''
as $$
declare
  call record;
begin
  delete from public.ai_calls where id = p_call and feature like 'proxy:%' returning user_id, credit_used into call;
  if found and call.credit_used then
    update public.ai_credits set balance = balance + 1, updated_at = now() where user_id = call.user_id;
  end if;
end;
$$;
revoke all on function public.ai_refund_server_call(bigint) from public, anon, authenticated;
grant execute on function public.ai_refund_server_call(bigint) to service_role;
