-- Migration: 20261206000002_auth_user_trigger.sql
-- Concern: Automatically provision a minimal public.profiles row when a user
--          is created in auth.users.

create schema if not exists private;
revoke all on schema private from public, anon;

-- Trigger function: creates a minimal profiles row on auth.users insert.
-- Caller: invoked solely by Postgres trigger on auth.users; revoked from all API roles.
-- Why: guarantees every signed-in user starts with role='student' and status='incomplete'
--      regardless of any client-supplied signup metadata.
create or replace function private.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
    insert into public.profiles (id, role, status, email)
    values (
        new.id,
        'student',
        'incomplete',
        nullif(left(btrim(coalesce(new.email, '')), 254), '')
    )
    on conflict (id) do nothing;

    return new;
end;
$$;

revoke all on function private.handle_new_user() from public, anon, authenticated;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
    after insert on auth.users
    for each row execute function private.handle_new_user();
