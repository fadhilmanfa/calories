-- Set when the user finishes (or skips) the Welcome screen; new accounts start false.
-- Accounts that existed before this column already chose their settings, so they are marked done.
-- Safe to re-run: the backfill only runs when the column is added.

do $$
begin
  if not exists (
    select 1 from information_schema.columns
    where table_schema = 'public' and table_name = 'profiles' and column_name = 'onboarded'
  ) then
    alter table public.profiles add column onboarded boolean not null default false;
    update public.profiles set onboarded = true;
  end if;
end $$;
