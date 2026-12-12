-- SEC-01: RLS, ownership policies, meal-photos bucket, and sync triggers.
-- Columns match RemoteFood/FoodSync.kt and RemoteProfile/ProfileSync.kt.
-- Policy names are the ones already in use, so re-running replaces them instead of duplicating.
-- Safe to re-run.

begin;

-- Trigger functions live here because PostgREST does not expose this schema.
create schema if not exists private;

-- Tables holding per-user rows. RLS without policies denies every client.
alter table public.food_entries enable row level security;
alter table public.profiles enable row level security;

-- PostgREST needs both the table privilege and a policy; anon gets neither.
grant select, insert, update, delete on public.food_entries to authenticated;
grant select, insert, update, delete on public.profiles to authenticated;
revoke all on public.food_entries from anon;
revoke all on public.profiles from anon;

-- food_entries: a row belongs to the user in user_id.
drop policy if exists "Users read own food" on public.food_entries;
create policy "Users read own food" on public.food_entries
    for select to authenticated
    using ((select auth.uid()) = user_id);

drop policy if exists "Users add own food" on public.food_entries;
create policy "Users add own food" on public.food_entries
    for insert to authenticated
    with check ((select auth.uid()) = user_id);

drop policy if exists "Users update own food" on public.food_entries;
create policy "Users update own food" on public.food_entries
    for update to authenticated
    using ((select auth.uid()) = user_id)
    with check ((select auth.uid()) = user_id);

drop policy if exists "Users delete own food" on public.food_entries;
create policy "Users delete own food" on public.food_entries
    for delete to authenticated
    using ((select auth.uid()) = user_id);

-- profiles: the row id is the auth user id.
drop policy if exists "Users read own profile" on public.profiles;
create policy "Users read own profile" on public.profiles
    for select to authenticated
    using ((select auth.uid()) = id);

drop policy if exists "Users add own profile" on public.profiles;
create policy "Users add own profile" on public.profiles
    for insert to authenticated
    with check ((select auth.uid()) = id);

drop policy if exists "Users update own profile" on public.profiles;
create policy "Users update own profile" on public.profiles
    for update to authenticated
    using ((select auth.uid()) = id)
    with check ((select auth.uid()) = id);

drop policy if exists "Users delete own profile" on public.profiles;
create policy "Users delete own profile" on public.profiles
    for delete to authenticated
    using ((select auth.uid()) = id);

-- meal-photos: objects live at <user id>/<meal uuid>.jpg (FoodSync.kt).
drop policy if exists "Users read own meal photos" on storage.objects;
create policy "Users read own meal photos" on storage.objects
    for select to authenticated
    using (
        bucket_id = 'meal-photos'
        and (storage.foldername(name))[1] = (select auth.uid()::text)
    );

drop policy if exists "Users upload own meal photos" on storage.objects;
create policy "Users upload own meal photos" on storage.objects
    for insert to authenticated
    with check (
        bucket_id = 'meal-photos'
        and (storage.foldername(name))[1] = (select auth.uid()::text)
    );

drop policy if exists "Users replace own meal photos" on storage.objects;
create policy "Users replace own meal photos" on storage.objects
    for update to authenticated
    using (
        bucket_id = 'meal-photos'
        and (storage.foldername(name))[1] = (select auth.uid()::text)
    )
    with check (
        bucket_id = 'meal-photos'
        and (storage.foldername(name))[1] = (select auth.uid()::text)
    );

drop policy if exists "Users delete own meal photos" on storage.objects;
create policy "Users delete own meal photos" on storage.objects
    for delete to authenticated
    using (
        bucket_id = 'meal-photos'
        and (storage.foldername(name))[1] = (select auth.uid()::text)
    );

-- Private bucket; the app downloads through an authenticated session.
-- Keep the existing 2 MiB limit; raise it only if the app's JPEGs need more room.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('meal-photos', 'meal-photos', false, 2097152, array['image/jpeg']::text[])
on conflict (id) do update
set public = false,
    file_size_limit = excluded.file_size_limit,
    allowed_mime_types = excluded.allowed_mime_types;

-- FoodSync.pull uses updated_at as its cursor. Recreate the shared function with its
-- existing body, then point the food_entries trigger at it.
create or replace function private.set_updated_at()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
    new.updated_at := now();
    return new;
end;
$$;

drop trigger if exists food_entries_set_updated_at on public.food_entries;
create trigger food_entries_set_updated_at
    before update on public.food_entries
    for each row
    execute function private.set_updated_at();

-- ProfileSync only updates profiles, so the row must exist before the first sync.
-- security definer, empty search_path, and the auth metadata name is copied into profiles.name.
create or replace function private.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
    insert into public.profiles (id, name)
    values (
        new.id,
        nullif(coalesce(new.raw_user_meta_data ->> 'full_name', new.raw_user_meta_data ->> 'name'), '')
    )
    on conflict (id) do nothing;
    return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
    after insert on auth.users
    for each row
    execute function private.handle_new_user();

create index if not exists food_entries_user_updated_idx
    on public.food_entries (user_id, updated_at);

commit;
