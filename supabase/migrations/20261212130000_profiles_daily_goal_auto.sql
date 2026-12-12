-- true: the app computes daily_goal from body data and pace (Mifflin-St Jeor); false: the user typed it.
-- Existing accounts switch to auto as well. Safe to re-run.
alter table public.profiles
  add column if not exists daily_goal_auto boolean not null default true;
