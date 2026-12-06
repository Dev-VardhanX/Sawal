-- Test 06: Subject year/semester check, branch normalization, case-insensitive uniqueness,
--          unit uniqueness, merge_subjects RPC, and function security/grants.
begin;
set local search_path = public, extensions;

select plan(17);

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

select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111601', 'student@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111602', 'faculty@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111603', 'admin@college.edu');

update public.profiles set role = 'student', status = 'active', name = 'Student S4', branch = 'CSE', year = 2, section = 'A', college_roll = 'R601' where id = '11111111-1111-1111-1111-111111111601';
update public.profiles set role = 'faculty', status = 'active', name = 'Faculty S4', department = 'CSE' where id = '11111111-1111-1111-1111-111111111602';
update public.profiles set role = 'admin', status = 'active', name = 'Admin S4' where id = '11111111-1111-1111-1111-111111111603';

-- 1. Year/semester mismatch is rejected.
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111602","role":"authenticated"}',
    true
);

select throws_ok(
    $$insert into public.subjects (branch, year, semester, name, created_by) values ('CSE', 1, 3, 'Operating Systems', '11111111-1111-1111-1111-111111111602')$$,
    '23514',
    null,
    'Subject rejects mismatched year and semester (year=1, semester=3)'
);

-- 2. Branch is normalized (trimmed + collapsed spaces) on write.
insert into public.subjects (id, branch, year, semester, name, created_by)
values ('22222222-2222-2222-2222-222222222601', '  Computer   Science  ', 2, 3, '  Data Structures  ', '11111111-1111-1111-1111-111111111602');

select is(
    (select branch || '|' || name from public.subjects where id = '22222222-2222-2222-2222-222222222601'),
    'Computer Science|Data Structures',
    'Subject normalizes branch spaces and trims name on write'
);

-- 3. Duplicate active subject names are rejected ignoring case and extra branch spaces.
select throws_ok(
    $$insert into public.subjects (branch, year, semester, name, created_by) values ('computer science', 2, 3, 'data structures', '11111111-1111-1111-1111-111111111602')$$,
    '23505',
    null,
    'Duplicate active subject name is rejected ignoring case and branch whitespace'
);

-- 4. Archived subject does NOT block a new non-archived subject with the same name.
insert into public.subjects (id, branch, year, semester, name, archived, created_by)
values ('22222222-2222-2222-2222-222222222602', 'Computer Science', 2, 3, 'Archived Course', true, '11111111-1111-1111-1111-111111111602');

select lives_ok(
    $$insert into public.subjects (id, branch, year, semester, name, created_by) values ('22222222-2222-2222-2222-222222222603', 'Computer Science', 2, 3, 'archived course', '11111111-1111-1111-1111-111111111602')$$,
    'Archived subject does not block creating an active subject with the same name'
);

-- 5. Unit name collision within the same subject is rejected ignoring case.
insert into public.units (id, subject_id, name, position)
values ('22222222-2222-2222-2222-222222222611', '22222222-2222-2222-2222-222222222601', 'Trees and Graphs', 0);

select throws_ok(
    $$insert into public.units (subject_id, name, position) values ('22222222-2222-2222-2222-222222222601', '  trees and graphs ', 1)$$,
    '23505',
    null,
    'Duplicate unit name within the same subject is rejected ignoring case'
);

-- Setup source subject (2222...603) with:
--   unit 'trees and graphs' (matches target unit 611 ignoring case -> should merge!)
--   unit 'Dynamic Programming' (distinct -> should move to target at position 1!)
--   question in 'trees and graphs' + quiz in 'trees and graphs'
insert into public.units (id, subject_id, name, position)
values
    ('22222222-2222-2222-2222-222222222612', '22222222-2222-2222-2222-222222222603', 'trees and graphs', 0),
    ('22222222-2222-2222-2222-222222222613', '22222222-2222-2222-2222-222222222603', 'Dynamic Programming', 1);

do $$
declare
    v_q jsonb;
begin
    v_q := public.create_question(
        '22222222-2222-2222-2222-222222222603'::uuid,
        '22222222-2222-2222-2222-222222222612'::uuid,
        'BFS uses which data structure?',
        '[{"body":"Queue"},{"body":"Stack"}]'::jsonb,
        array[0]
    );
    perform set_config('test.s4_qid', v_q ->> 'id', true);
end $$;

reset role;
insert into public.quizzes (id, title, subject_id, unit_id, kind, status, created_by)
values (
    '33333333-3333-3333-3333-333333333601',
    'Source Quiz',
    '22222222-2222-2222-2222-222222222603',
    '22222222-2222-2222-2222-222222222612',
    'open',
    'published',
    '11111111-1111-1111-1111-111111111602'
);

insert into public.quiz_quiz_questions (quiz_id, question_id, position)
values ('33333333-3333-3333-3333-333333333601', current_setting('test.s4_qid')::uuid, 0);

set local role authenticated;
-- 6-7. merge_subjects is blocked for faculty and students.
select throws_ok(
    $$select public.merge_subjects('22222222-2222-2222-2222-222222222603'::uuid, '22222222-2222-2222-2222-222222222601'::uuid)$$,
    '42501',
    null,
    'Faculty cannot call merge_subjects'
);

set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111601","role":"authenticated"}',
    true
);
select throws_ok(
    $$select public.merge_subjects('22222222-2222-2222-2222-222222222603'::uuid, '22222222-2222-2222-2222-222222222601'::uuid)$$,
    '42501',
    null,
    'Student cannot call merge_subjects'
);

-- 8. Admin cannot merge a subject into itself.
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111603","role":"authenticated"}',
    true
);
select throws_ok(
    $$select public.merge_subjects('22222222-2222-2222-2222-222222222601'::uuid, '22222222-2222-2222-2222-222222222601'::uuid)$$,
    '22023',
    null,
    'merge_subjects rejects merging a subject into itself'
);

-- 9-14. Admin merge moves/merges units, re-points questions and quizzes, and deletes source subject.
select is(
    (public.merge_subjects('22222222-2222-2222-2222-222222222603'::uuid, '22222222-2222-2222-2222-222222222601'::uuid) ->> 'merged_units')::integer,
    1,
    'merge_subjects merges 1 colliding unit into the target unit'
);

select is_empty(
    $$select * from public.subjects where id = '22222222-2222-2222-2222-222222222603'$$,
    'Source subject is deleted after merge'
);

select is(
    (select count(*)::integer from public.units where subject_id = '22222222-2222-2222-2222-222222222601'),
    2,
    'Target subject now has 2 units (merged + moved)'
);

select is(
    (select position from public.units where id = '22222222-2222-2222-2222-222222222613'),
    1,
    'Moved distinct unit is appended after existing target units'
);

select is(
    (select subject_id::text || '|' || unit_id::text from public.quiz_questions where id = current_setting('test.s4_qid')::uuid),
    '22222222-2222-2222-2222-222222222601|22222222-2222-2222-2222-222222222611',
    'Question subject_id and unit_id are re-pointed to target subject and merged target unit'
);

select is(
    (select subject_id::text || '|' || unit_id::text from public.quizzes where id = '33333333-3333-3333-3333-333333333601'),
    '22222222-2222-2222-2222-222222222601|22222222-2222-2222-2222-222222222611',
    'Quiz subject_id and unit_id are re-pointed to target subject and merged target unit'
);

-- 15-17. Security & grant checks for merge_subjects and private trigger helpers.
reset role;
select ok(
    (
        select p.prosecdef
           and exists (select 1 from unnest(p.proconfig) c where c in ('search_path=', 'search_path=""'))
           and not has_function_privilege('public', p.oid, 'EXECUTE')
           and not has_function_privilege('anon', p.oid, 'EXECUTE')
           and has_function_privilege('authenticated', p.oid, 'EXECUTE')
        from pg_proc p
        where p.pronamespace = 'public'::regnamespace
          and p.proname = 'merge_subjects'
    ),
    'merge_subjects is security definer, pinned search_path, revoked from public/anon, granted to authenticated'
);

select ok(
    not has_function_privilege('authenticated', 'private.normalize_subject_fields()', 'EXECUTE')
    and not has_function_privilege('authenticated', 'private.normalize_unit_fields()', 'EXECUTE'),
    'private trigger helpers are not executable by authenticated'
);

-- 17. Verify anon has no privilege on merge_subjects at runtime.
set local role anon;
select throws_ok(
    $$select public.merge_subjects(gen_random_uuid(), gen_random_uuid())$$,
    '42501',
    null,
    'anon cannot execute merge_subjects'
);

reset role;
select * from finish();
rollback;
