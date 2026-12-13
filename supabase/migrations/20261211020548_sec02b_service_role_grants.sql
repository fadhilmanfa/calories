-- SEC-02b: the delete-account Edge Function acts as service_role, which bypasses RLS
-- but still needs the table privileges. Without these, deleting the user's rows fails.
-- Safe to re-run.

begin;

grant select, insert, update, delete on public.food_entries to service_role;
grant select, insert, update, delete on public.profiles to service_role;

commit;
