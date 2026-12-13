-- Weekly weigh-ins (WeightSync.kt) and birth date, so age no longer needs updating by hand.
-- Same ownership model as food_entries: RLS, a row belongs to user_id, soft deletes via deleted_at.
-- Safe to re-run.

alter table public.profiles
  add column if not exists birth_date date check (birth_date >= '1900-01-01');

create table if not exists public.weight_entries (
  id uuid primary key,
  user_id uuid not null references auth.users (id) on delete cascade,
  measured_at timestamptz not null,
  weight_kg numeric not null check (weight_kg between 20 and 400),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz
);
create index if not exists weight_entries_user_updated on public.weight_entries (user_id, updated_at);

drop trigger if exists weight_entries_set_updated_at on public.weight_entries;
create trigger weight_entries_set_updated_at before update on public.weight_entries
  for each row execute function private.set_updated_at();

alter table public.weight_entries enable row level security;
grant select, insert, update, delete on public.weight_entries to authenticated;
revoke all on public.weight_entries from anon;

drop policy if exists "Users read own weight" on public.weight_entries;
create policy "Users read own weight" on public.weight_entries
  for select to authenticated using ((select auth.uid()) = user_id);

drop policy if exists "Users add own weight" on public.weight_entries;
create policy "Users add own weight" on public.weight_entries
  for insert to authenticated with check ((select auth.uid()) = user_id);

drop policy if exists "Users update own weight" on public.weight_entries;
create policy "Users update own weight" on public.weight_entries
  for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);

drop policy if exists "Users delete own weight" on public.weight_entries;
create policy "Users delete own weight" on public.weight_entries
  for delete to authenticated using ((select auth.uid()) = user_id);
