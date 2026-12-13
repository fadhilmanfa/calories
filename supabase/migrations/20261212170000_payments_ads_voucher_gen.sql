-- Pro bought through Midtrans (one-time, period_days each), Free credits from rewarded ads,
-- and a voucher generator for admins. Safe to re-run.

alter table public.ai_config
  add column if not exists pro_price_idr int not null default 25000 check (pro_price_idr > 0),
  add column if not exists pro_period_days int not null default 30 check (pro_period_days between 1 and 366),
  -- On only while testing with AdMob test ads, which never send SSV callbacks: the app then reports the reward itself.
  add column if not exists allow_client_ad_rewards boolean not null default false;

-- One row per Midtrans checkout. Written by the midtrans-checkout / midtrans-webhook functions.
create table if not exists public.payments (
  order_id text primary key,
  user_id uuid not null references auth.users (id) on delete cascade,
  provider text not null default 'midtrans',
  amount_idr int not null check (amount_idr > 0),
  period_days int not null check (period_days > 0),
  status text not null default 'pending' check (status in ('pending', 'paid', 'failed')),
  pro_until timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index if not exists payments_user_status on public.payments (user_id, status, pro_until);
alter table public.payments enable row level security;
revoke all on public.payments from anon, authenticated;
grant select on public.payments to authenticated;
grant select, insert, update, delete on public.payments to service_role;
drop policy if exists "payments_select_own" on public.payments;
create policy "payments_select_own" on public.payments
  for select to authenticated using ((select auth.uid()) = user_id);

-- One row per rewarded ad; transaction_id (from AdMob SSV, or generated in test mode) stops double rewards.
create table if not exists public.ad_rewards (
  transaction_id text primary key,
  user_id uuid not null references auth.users (id) on delete cascade,
  verified boolean not null,
  created_at timestamptz not null default now()
);
create index if not exists ad_rewards_user_created on public.ad_rewards (user_id, created_at);
alter table public.ad_rewards enable row level security;
revoke all on public.ad_rewards from anon, authenticated;
grant select, insert, delete on public.ad_rewards to service_role;

-- Pro end time from a subscription, voucher or paid order; null when Pro isn't active.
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
              where user_id = p_user and pro_until > now()), '-infinity'),
    coalesce((select max(pro_until) from public.payments
              where user_id = p_user and status = 'paid' and pro_until > now()), '-infinity')
  ), '-infinity'::timestamptz);
$$;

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
  voucher_until timestamptz;
  pro_until timestamptz;
  cfg record;
begin
  if uid is null then
    raise exception 'not signed in';
  end if;
  select pro_daily_limit, free_daily_ad_limit, pro_price_idr, pro_period_days into cfg from public.ai_config where id = 1;
  select expires_at into sub_until from public.subscriptions
    where user_id = uid and status in ('active', 'grace') and expires_at > now();
  select max(r.pro_until) into voucher_until from public.voucher_redemptions r where r.user_id = uid and r.pro_until > now();
  pro_until := public.ai_pro_until(uid);
  return jsonb_build_object(
    'plan', (select ai_plan from public.profiles where id = uid),
    'pro_active', pro_until is not null,
    'pro_source', case when pro_until is null then null
                       when sub_until = pro_until then 'subscription'
                       when voucher_until = pro_until then 'voucher'
                       else 'payment' end,
    'pro_until', pro_until,
    'credits', coalesce((select balance from public.ai_credits where user_id = uid), 0),
    'used_today', (select count(*) from public.ai_calls
                   where user_id = uid and feature like 'proxy:%' and created_at > now() - interval '24 hours'),
    'ads_today', (select count(*) from public.ad_rewards
                  where user_id = uid and created_at > now() - interval '24 hours'),
    'pro_daily_limit', cfg.pro_daily_limit,
    'free_daily_ad_limit', cfg.free_daily_ad_limit,
    'pro_price_idr', cfg.pro_price_idr,
    'pro_period_days', cfg.pro_period_days
  );
end;
$$;

-- Called by midtrans-webhook once Midtrans confirms the money. Idempotent: a repeated notification does nothing.
create or replace function public.ai_mark_payment_paid(p_order text)
returns jsonb
language plpgsql
security invoker
set search_path = ''
as $$
declare
  p public.payments%rowtype;
  new_until timestamptz;
begin
  select * into p from public.payments where order_id = p_order for update;
  if not found then
    return jsonb_build_object('status', 'unknown_order');
  end if;
  if p.status = 'paid' then
    return jsonb_build_object('status', 'already_paid', 'pro_until', p.pro_until);
  end if;
  -- Bought while Pro is still running: the new days start when the current ones end.
  new_until := greatest(now(), coalesce(public.ai_pro_until(p.user_id), now())) + make_interval(days => p.period_days);
  update public.payments set status = 'paid', pro_until = new_until, updated_at = now() where order_id = p_order;
  update public.profiles set ai_plan = 'pro' where id = p.user_id;
  return jsonb_build_object('status', 'ok', 'pro_until', new_until);
end;
$$;
revoke all on function public.ai_mark_payment_paid(text) from public, anon, authenticated;
grant execute on function public.ai_mark_payment_paid(text) to service_role;

-- One Free credit per rewarded ad, at most free_daily_ad_limit per rolling 24 h.
-- Returns {"status": "ok" | "duplicate" | "daily_limit"}.
create or replace function public.ai_grant_ad_credit(p_user uuid, p_transaction text, p_verified boolean)
returns jsonb
language plpgsql
security invoker
set search_path = ''
as $$
declare
  daily_limit int;
begin
  perform pg_advisory_xact_lock(hashtext('ai_grant_ad_credit:' || p_user::text));
  if exists (select 1 from public.ad_rewards where transaction_id = p_transaction) then
    return jsonb_build_object('status', 'duplicate');
  end if;
  select free_daily_ad_limit into daily_limit from public.ai_config where id = 1;
  if (select count(*) from public.ad_rewards
      where user_id = p_user and created_at > now() - interval '24 hours') >= daily_limit then
    return jsonb_build_object('status', 'daily_limit');
  end if;
  insert into public.ad_rewards (transaction_id, user_id, verified) values (p_transaction, p_user, p_verified);
  insert into public.ai_credits (user_id, balance) values (p_user, 1)
    on conflict (user_id) do update set balance = public.ai_credits.balance + 1, updated_at = now();
  return jsonb_build_object('status', 'ok');
end;
$$;
revoke all on function public.ai_grant_ad_credit(uuid, text, boolean) from public, anon, authenticated;
grant execute on function public.ai_grant_ad_credit(uuid, text, boolean) to service_role;

-- Test mode only (allow_client_ad_rewards): the app reports a watched test ad itself.
create or replace function public.claim_test_ad_reward()
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
begin
  if auth.uid() is null then
    raise exception 'not signed in';
  end if;
  if not (select allow_client_ad_rewards from public.ai_config where id = 1) then
    return jsonb_build_object('status', 'disabled');
  end if;
  return public.ai_grant_ad_credit(auth.uid(), 'test:' || gen_random_uuid()::text, false);
end;
$$;
revoke all on function public.claim_test_ad_reward() from public, anon;
grant execute on function public.claim_test_ad_reward() to authenticated;

-- Admin helper for the SQL editor: makes p_count random codes like "CAL-7KQ2M9XA".
-- Example: select * from public.generate_vouchers(20, 7, 'LAUNCH', 1, now() + interval '30 days', 'Launch week');
create or replace function public.generate_vouchers(
  p_count int,
  p_days int,
  p_prefix text default 'CAL',
  p_max_redemptions int default 1,
  p_valid_until timestamptz default null,
  p_note text default null
)
returns setof text
language plpgsql
security invoker
set search_path = ''
as $$
declare
  -- No 0/O or 1/I, so codes read aloud or typed from a screenshot don't get mixed up.
  alphabet constant text := 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  bytes bytea;
  new_code text;
  made int := 0;
begin
  if p_count not between 1 and 1000 then
    raise exception 'p_count must be 1-1000';
  end if;
  while made < p_count loop
    bytes := extensions.gen_random_bytes(8);
    new_code := upper(p_prefix) || '-';
    for i in 0..7 loop
      new_code := new_code || substr(alphabet, get_byte(bytes, i) % 32 + 1, 1);
    end loop;
    insert into public.vouchers (code, duration_days, max_redemptions, valid_until, note)
      values (new_code, p_days, p_max_redemptions, p_valid_until, p_note)
      on conflict (code) do nothing;
    if found then
      made := made + 1;
      return next new_code;
    end if;
  end loop;
end;
$$;
revoke all on function public.generate_vouchers(int, int, text, int, timestamptz, text) from public, anon, authenticated;
grant execute on function public.generate_vouchers(int, int, text, int, timestamptz, text) to service_role;
