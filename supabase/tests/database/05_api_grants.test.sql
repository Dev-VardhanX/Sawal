-- Test 05: Least-privilege API grants on tables, schemas, and private RLS helpers.
begin;
set local search_path = public, extensions;

select plan(26);

create function pg_temp.create_auth_user(p_id uuid, p_email text)
returns void
language plpgsql
as $$
begin
    insert into auth.users (
        instance_id, id, aud, role, email, encrypted_password,
        email_confirmed_at, raw_app_meta_data, raw_user_meta_data,
        created_at, updated_at
    )
    values (
        '00000000-0000-0000-0000-000000000000',
        p_id,
        'authenticated',
        'authenticated',
        p_email,
        '',
        now(),
        '{"provider":"email","providers":["email"]}'::jsonb,
        '{}'::jsonb,
        now(),
        now()
    );
end;
$$;

-- 1. authenticated can SELECT profiles.
select ok(
    has_table_privilege('authenticated', 'public.profiles', 'SELECT'),
    'authenticated has SELECT privilege on public.profiles'
);

-- 2-5. authenticated cannot INSERT, UPDATE, or DELETE profiles, quiz_answer_keys,
--      quiz_attempts, or quiz_attempt_questions.
select ok(
    not has_table_privilege('authenticated', 'public.profiles', 'INSERT')
    and not has_table_privilege('authenticated', 'public.profiles', 'UPDATE')
    and not has_table_privilege('authenticated', 'public.profiles', 'DELETE'),
    'authenticated has no INSERT/UPDATE/DELETE privileges on public.profiles'
);

select ok(
    not has_table_privilege('authenticated', 'public.quiz_answer_keys', 'INSERT')
    and not has_table_privilege('authenticated', 'public.quiz_answer_keys', 'UPDATE')
    and not has_table_privilege('authenticated', 'public.quiz_answer_keys', 'DELETE'),
    'authenticated has no INSERT/UPDATE/DELETE privileges on public.quiz_answer_keys'
);

select ok(
    not has_table_privilege('authenticated', 'public.quiz_attempts', 'INSERT')
    and not has_table_privilege('authenticated', 'public.quiz_attempts', 'UPDATE')
    and not has_table_privilege('authenticated', 'public.quiz_attempts', 'DELETE'),
    'authenticated has no INSERT/UPDATE/DELETE privileges on public.quiz_attempts'
);

select ok(
    not has_table_privilege('authenticated', 'public.quiz_attempt_questions', 'INSERT')
    and not has_table_privilege('authenticated', 'public.quiz_attempt_questions', 'UPDATE')
    and not has_table_privilege('authenticated', 'public.quiz_attempt_questions', 'DELETE'),
    'authenticated has no INSERT/UPDATE/DELETE privileges on public.quiz_attempt_questions'
);

-- 6-15. anon has NO table privileges on any of the 10 public tables.
select ok(
    not has_table_privilege('anon', 'public.profiles', 'SELECT,INSERT,UPDATE,DELETE'),
    'anon has no privileges on public.profiles'
);
select ok(
    not has_table_privilege('anon', 'public.subjects', 'SELECT,INSERT,UPDATE,DELETE'),
    'anon has no privileges on public.subjects'
);
select ok(
    not has_table_privilege('anon', 'public.units', 'SELECT,INSERT,UPDATE,DELETE'),
    'anon has no privileges on public.units'
);
select ok(
    not has_table_privilege('anon', 'public.quiz_questions', 'SELECT,INSERT,UPDATE,DELETE'),
    'anon has no privileges on public.quiz_questions'
);
select ok(
    not has_table_privilege('anon', 'public.quiz_options', 'SELECT,INSERT,UPDATE,DELETE'),
    'anon has no privileges on public.quiz_options'
);
select ok(
    not has_table_privilege('anon', 'public.quiz_answer_keys', 'SELECT,INSERT,UPDATE,DELETE'),
    'anon has no privileges on public.quiz_answer_keys'
);
select ok(
    not has_table_privilege('anon', 'public.quizzes', 'SELECT,INSERT,UPDATE,DELETE'),
    'anon has no privileges on public.quizzes'
);
select ok(
    not has_table_privilege('anon', 'public.quiz_quiz_questions', 'SELECT,INSERT,UPDATE,DELETE'),
    'anon has no privileges on public.quiz_quiz_questions'
);
select ok(
    not has_table_privilege('anon', 'public.quiz_attempts', 'SELECT,INSERT,UPDATE,DELETE'),
    'anon has no privileges on public.quiz_attempts'
);
select ok(
    not has_table_privilege('anon', 'public.quiz_attempt_questions', 'SELECT,INSERT,UPDATE,DELETE'),
    'anon has no privileges on public.quiz_attempt_questions'
);

-- 16-17. authenticated has USAGE on schemas public and private.
select ok(
    has_schema_privilege('authenticated', 'public', 'USAGE'),
    'authenticated has USAGE on schema public'
);
select ok(
    has_schema_privilege('authenticated', 'private', 'USAGE'),
    'authenticated has USAGE on schema private'
);

-- 18-19. In private schema, only the 3 RLS helpers are executable by authenticated.
select ok(
    has_function_privilege('authenticated', 'private.is_active_user()', 'EXECUTE')
    and has_function_privilege('authenticated', 'private.is_active_faculty()', 'EXECUTE')
    and has_function_privilege('authenticated', 'private.is_active_admin()', 'EXECUTE'),
    'authenticated can execute the three RLS helper functions in private'
);
select ok(
    not has_function_privilege('authenticated', 'private.handle_new_user()', 'EXECUTE')
    and not has_function_privilege('authenticated', 'private.format_initials(text)', 'EXECUTE')
    and not has_function_privilege('authenticated', 'private.serialize_attempt_payload(uuid)', 'EXECUTE'),
    'authenticated cannot execute non-helper functions in private'
);

-- 20. Runtime test: authenticated user can select their own profile row.
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111501', 'grantuser@college.edu');

set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111501","role":"authenticated"}',
    true
);

select is(
    (select id::text from public.profiles where id = '11111111-1111-1111-1111-111111111501'::uuid),
    '11111111-1111-1111-1111-111111111501',
    'authenticated user can select their own profile row at runtime'
);

-- 21. authenticated has SELECT only (no INSERT/UPDATE/DELETE) on public.quiz_questions.
select ok(
    has_table_privilege('authenticated', 'public.quiz_questions', 'SELECT')
    and not has_table_privilege('authenticated', 'public.quiz_questions', 'INSERT')
    and not has_table_privilege('authenticated', 'public.quiz_questions', 'UPDATE')
    and not has_table_privilege('authenticated', 'public.quiz_questions', 'DELETE'),
    'authenticated has SELECT only (no INSERT/UPDATE/DELETE) on public.quiz_questions'
);

-- 22. remove_question(uuid) is revoked from public/anon and granted to authenticated.
select ok(
    has_function_privilege('authenticated', 'public.remove_question(uuid)', 'EXECUTE')
    and not has_function_privilege('public', 'public.remove_question(uuid)', 'EXECUTE')
    and not has_function_privilege('anon', 'public.remove_question(uuid)', 'EXECUTE'),
    'remove_question(uuid) execute is granted to authenticated only'
);

-- 23-24. authenticated has SELECT only (no INSERT/UPDATE/DELETE) on quizzes and quiz_quiz_questions.
select ok(
    has_table_privilege('authenticated', 'public.quizzes', 'SELECT')
    and not has_table_privilege('authenticated', 'public.quizzes', 'INSERT')
    and not has_table_privilege('authenticated', 'public.quizzes', 'UPDATE')
    and not has_table_privilege('authenticated', 'public.quizzes', 'DELETE'),
    'authenticated has SELECT only (no INSERT/UPDATE/DELETE) on public.quizzes'
);

select ok(
    has_table_privilege('authenticated', 'public.quiz_quiz_questions', 'SELECT')
    and not has_table_privilege('authenticated', 'public.quiz_quiz_questions', 'INSERT')
    and not has_table_privilege('authenticated', 'public.quiz_quiz_questions', 'UPDATE')
    and not has_table_privilege('authenticated', 'public.quiz_quiz_questions', 'DELETE'),
    'authenticated has SELECT only (no INSERT/UPDATE/DELETE) on public.quiz_quiz_questions'
);

-- 25. Quiz builder RPCs (no overloads) are revoked from public/anon and granted to authenticated.
select ok(
    (
        select count(*) = 1
        from pg_proc p
        where p.pronamespace = 'public'::regnamespace
          and p.proname = 'create_quiz'
    )
    and (
        select count(*) = 1
        from pg_proc p
        where p.pronamespace = 'public'::regnamespace
          and p.proname = 'update_quiz'
    )
    and has_function_privilege(
        'authenticated',
        'public.create_quiz(text,uuid,uuid,boolean,boolean,integer,uuid[],public.quiz_kind,timestamptz,timestamptz,integer,integer,integer,integer,public.leaderboard_visibility)',
        'EXECUTE'
    )
    and not has_function_privilege(
        'public',
        'public.create_quiz(text,uuid,uuid,boolean,boolean,integer,uuid[],public.quiz_kind,timestamptz,timestamptz,integer,integer,integer,integer,public.leaderboard_visibility)',
        'EXECUTE'
    )
    and not has_function_privilege(
        'anon',
        'public.create_quiz(text,uuid,uuid,boolean,boolean,integer,uuid[],public.quiz_kind,timestamptz,timestamptz,integer,integer,integer,integer,public.leaderboard_visibility)',
        'EXECUTE'
    )
    and has_function_privilege(
        'authenticated',
        'public.update_quiz(uuid,text,uuid,uuid,boolean,boolean,integer,uuid[],public.quiz_kind,timestamptz,timestamptz,integer,integer,integer,integer,public.leaderboard_visibility)',
        'EXECUTE'
    )
    and not has_function_privilege(
        'public',
        'public.update_quiz(uuid,text,uuid,uuid,boolean,boolean,integer,uuid[],public.quiz_kind,timestamptz,timestamptz,integer,integer,integer,integer,public.leaderboard_visibility)',
        'EXECUTE'
    )
    and not has_function_privilege(
        'anon',
        'public.update_quiz(uuid,text,uuid,uuid,boolean,boolean,integer,uuid[],public.quiz_kind,timestamptz,timestamptz,integer,integer,integer,integer,public.leaderboard_visibility)',
        'EXECUTE'
    )
    and has_function_privilege('authenticated', 'public.set_quiz_status(uuid,public.quiz_status)', 'EXECUTE')
    and not has_function_privilege('public', 'public.set_quiz_status(uuid,public.quiz_status)', 'EXECUTE')
    and not has_function_privilege('anon', 'public.set_quiz_status(uuid,public.quiz_status)', 'EXECUTE')
    and has_function_privilege('authenticated', 'public.delete_quiz(uuid)', 'EXECUTE')
    and not has_function_privilege('public', 'public.delete_quiz(uuid)', 'EXECUTE')
    and not has_function_privilege('anon', 'public.delete_quiz(uuid)', 'EXECUTE'),
    'Quiz builder RPCs (single signature each) execute are granted to authenticated only'
);

-- 26. Live quiz RPCs (get_server_time, show_question) execute are granted to authenticated only.
select ok(
    has_function_privilege('authenticated', 'public.get_server_time()', 'EXECUTE')
    and not has_function_privilege('public', 'public.get_server_time()', 'EXECUTE')
    and not has_function_privilege('anon', 'public.get_server_time()', 'EXECUTE')
    and has_function_privilege('authenticated', 'public.show_question(uuid,integer)', 'EXECUTE')
    and not has_function_privilege('public', 'public.show_question(uuid,integer)', 'EXECUTE')
    and not has_function_privilege('anon', 'public.show_question(uuid,integer)', 'EXECUTE'),
    'get_server_time() and show_question(uuid,integer) execute are granted to authenticated only'
);

reset role;
select * from finish();
rollback;
