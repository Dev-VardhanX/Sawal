-- Migration: 20261206000008_api_grants.sql
-- Concern: Explicit least-privilege table and schema GRANTs for API roles
--          (anon and authenticated), matching the RLS policies in 003.

-- 1. Ensure schema usage is explicit for authenticated and locked down on private.
grant usage on schema public to authenticated;
revoke all on schema private from public, anon;
grant usage on schema private to authenticated;

-- Keep only the three RLS helper functions executable by authenticated in private.
revoke all on all functions in schema private from public, anon, authenticated;
grant execute on function private.is_active_user() to authenticated;
grant execute on function private.is_active_faculty() to authenticated;
grant execute on function private.is_active_admin() to authenticated;

-- 2. Reset all public table privileges for API roles so local and hosted match.
revoke all on all tables in schema public from anon, authenticated;

-- 3. Grant the minimum table privileges to authenticated derived from 003_rls_policies.sql.
--    anon receives NO privileges on any public table.
--    No sequences exist in public (all primary keys use uuid / gen_random_uuid()).

-- profiles: profiles_select_own_or_admin (writes go through security definer RPCs only)
grant select on table public.profiles to authenticated;

-- subjects: select, insert, update, delete policies exist for authenticated faculty/admin
grant select, insert, update, delete on table public.subjects to authenticated;

-- units: select, insert, update, delete policies exist for authenticated faculty/admin
grant select, insert, update, delete on table public.units to authenticated;

-- quiz_questions: select and update (soft-delete) policies exist; inserts go via create_question()
grant select, update on table public.quiz_questions to authenticated;

-- quiz_options: select only; writes go through create_question() / update_question()
grant select on table public.quiz_options to authenticated;

-- quiz_answer_keys: select only (RLS restricts to authoring active faculty and admins)
grant select on table public.quiz_answer_keys to authenticated;

-- quizzes: select, insert, update, delete policies exist for authenticated faculty/admin
grant select, insert, update, delete on table public.quizzes to authenticated;

-- quiz_quiz_questions: select, insert, update, delete policies exist for authenticated faculty/admin
grant select, insert, update, delete on table public.quiz_quiz_questions to authenticated;

-- quiz_attempts: select only; all writes go through security definer RPCs
grant select on table public.quiz_attempts to authenticated;

-- quiz_attempt_questions: select only; all writes go through security definer RPCs
grant select on table public.quiz_attempt_questions to authenticated;

-- 4. Prevent accidental auto-grants on future tables created by postgres.
alter default privileges for role postgres in schema public
    revoke all on tables from anon, authenticated;

alter default privileges for role postgres in schema private
    revoke all on functions from public, anon, authenticated;
