-- SEC-02: least privilege for the Data API roles.
-- RLS decides which rows a user sees; these grants decide which verbs reach the table at all.
-- PostgREST needs only SELECT/INSERT/UPDATE/DELETE. TRUNCATE ignores RLS, so authenticated must not hold it.
-- Safe to re-run.

begin;

revoke all on public.food_entries from anon, authenticated;
revoke all on public.profiles from anon, authenticated;

grant select, insert, update, delete on public.food_entries to authenticated;
grant select, insert, update, delete on public.profiles to authenticated;

commit;
