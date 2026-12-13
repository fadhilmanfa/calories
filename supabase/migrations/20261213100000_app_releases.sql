-- In-app updates for the directly shared APK (no Play Store yet).
-- scripts/release.sh uploads the APK to the "releases" bucket, then adds a row here with the service_role key.
-- Anyone may read, signed out too: the update sheet also shows on Login. Only service_role writes.
-- Safe to re-run.

create table if not exists public.app_releases (
  version_code int primary key check (version_code > 0),
  version_name text not null,
  notes text not null default '',
  -- Object path inside the "releases" bucket, e.g. calories-2.apk.
  apk_path text not null,
  sha256 text not null check (sha256 ~ '^[0-9a-f]{64}$'),
  size_bytes bigint not null check (size_bytes > 0),
  -- Installed versions below this must update before using the app.
  min_version_code int not null default 1,
  created_at timestamptz not null default now()
);

alter table public.app_releases enable row level security;

drop policy if exists app_releases_read on public.app_releases;
create policy app_releases_read on public.app_releases for select to anon, authenticated using (true);

revoke all on public.app_releases from anon, authenticated;
grant select on public.app_releases to anon, authenticated;
grant select, insert, update, delete on public.app_releases to service_role;

-- Public bucket: the APK downloads by URL without a session. 50 MB is the free plan's file limit.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('releases', 'releases', true, 52428800, array['application/vnd.android.package-archive'])
on conflict (id) do update set
  public = excluded.public,
  file_size_limit = excluded.file_size_limit,
  allowed_mime_types = excluded.allowed_mime_types;
