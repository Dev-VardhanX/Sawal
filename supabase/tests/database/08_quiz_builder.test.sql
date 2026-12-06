-- Test 08: S6 open quiz builder RPCs, validation, status transitions, attempt lock,
--          delete_quiz rules, direct write revocation, and published-quiz remove_question guard.
begin;
set local search_path = public, extensions;

select plan(28);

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

-- Seed users: student, pending faculty, fac1, fac2, admin
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111801', 's8_student@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111802', 's8_pending@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111803', 's8_fac1@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111804', 's8_fac2@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111805', 's8_admin@college.edu');

update public.profiles
set role = 'student', status = 'active', name = 'S8 Student', branch = 'CSE', year = 2, section = 'A', college_roll = 'S8-001'
where id = '11111111-1111-1111-1111-111111111801';

update public.profiles
set role = 'faculty', status = 'pending', name = 'S8 Pending', department = 'CSE'
where id = '11111111-1111-1111-1111-111111111802';

update public.profiles
set role = 'faculty', status = 'active', name = 'S8 Fac1', department = 'CSE'
where id = '11111111-1111-1111-1111-111111111803';

update public.profiles
set role = 'faculty', status = 'active', name = 'S8 Fac2', department = 'CSE'
where id = '11111111-1111-1111-1111-111111111804';

update public.profiles
set role = 'admin', status = 'active', name = 'S8 Admin'
where id = '11111111-1111-1111-1111-111111111805';

-- Subjects & units
insert into public.subjects (id, branch, year, semester, name, created_by)
values
    ('22222222-2222-2222-2222-222222222801', 'CSE', 2, 3, 'Algorithms S8', '11111111-1111-1111-1111-111111111803'),
    ('22222222-2222-2222-2222-222222222802', 'CSE', 2, 3, 'Networks S8', '11111111-1111-1111-1111-111111111803');

insert into public.units (id, subject_id, name, position)
values ('22222222-2222-2222-2222-222222222811', '22222222-2222-2222-2222-222222222801', 'Sorting', 0);

-- Create test questions as fac1 (2 active in Algorithms, 1 removed in Algorithms, 1 active in Networks)
do $$
declare
    v_q1 jsonb;
    v_q2 jsonb;
    v_q3 jsonb;
    v_q_other jsonb;
    v_q_rem jsonb;
begin
    perform set_config(
        'request.jwt.claims',
        '{"sub":"11111111-1111-1111-1111-111111111803","role":"authenticated"}',
        true
    );
    set local role authenticated;

    v_q1 := public.create_question(
        '22222222-2222-2222-2222-222222222801'::uuid,
        '22222222-2222-2222-2222-222222222811'::uuid,
        'Merge sort time complexity?',
        '[{"body":"O(n log n)"},{"body":"O(n^2)"}]'::jsonb,
        array[0]
    );
    v_q2 := public.create_question(
        '22222222-2222-2222-2222-222222222801'::uuid,
        '22222222-2222-2222-2222-222222222811'::uuid,
        'Quicksort worst case?',
        '[{"body":"O(n^2)"},{"body":"O(1)"}]'::jsonb,
        array[0]
    );
    v_q3 := public.create_question(
        '22222222-2222-2222-2222-222222222801'::uuid,
        '22222222-2222-2222-2222-222222222811'::uuid,
        'Binary search requires sorted input?',
        '[{"body":"Yes"},{"body":"No"}]'::jsonb,
        array[0]
    );
    v_q_other := public.create_question(
        '22222222-2222-2222-2222-222222222802'::uuid,
        null,
        'TCP is connection-oriented?',
        '[{"body":"Yes"},{"body":"No"}]'::jsonb,
        array[0]
    );
    v_q_rem := public.create_question(
        '22222222-2222-2222-2222-222222222801'::uuid,
        null,
        'Removed question',
        '[{"body":"A"},{"body":"B"}]'::jsonb,
        array[0]
    );
    perform public.remove_question((v_q_rem ->> 'id')::uuid);

    perform set_config('test.s8_q1', v_q1 ->> 'id', true);
    perform set_config('test.s8_q2', v_q2 ->> 'id', true);
    perform set_config('test.s8_q3', v_q3 ->> 'id', true);
    perform set_config('test.s8_q_other', v_q_other ->> 'id', true);
    perform set_config('test.s8_q_rem', v_q_rem ->> 'id', true);
end $$;

-- 1. Student cannot create quizzes
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111801","role":"authenticated"}',
    true
);
select throws_ok(
    format(
        $$select public.create_quiz('Student Quiz', '22222222-2222-2222-2222-222222222801'::uuid, null, false, false, null, array[%L::uuid])$$,
        current_setting('test.s8_q1')
    ),
    '42501',
    null,
    'Student cannot call create_quiz'
);

-- 2. Pending faculty cannot create quizzes
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111802","role":"authenticated"}',
    true
);
select throws_ok(
    format(
        $$select public.create_quiz('Pending Quiz', '22222222-2222-2222-2222-222222222801'::uuid, null, false, false, null, array[%L::uuid])$$,
        current_setting('test.s8_q1')
    ),
    '42501',
    null,
    'Pending faculty cannot call create_quiz'
);

-- 3-8. Validation checks as active faculty (fac1)
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111803","role":"authenticated"}',
    true
);
select throws_ok(
    format(
        $$select public.create_quiz('Wrong Sub Quiz', '22222222-2222-2222-2222-222222222801'::uuid, null, false, false, null, array[%L::uuid])$$,
        current_setting('test.s8_q_other')
    ),
    '22023',
    null,
    'create_quiz rejects question belonging to another subject'
);

select throws_ok(
    format(
        $$select public.create_quiz('Removed Q Quiz', '22222222-2222-2222-2222-222222222801'::uuid, null, false, false, null, array[%L::uuid])$$,
        current_setting('test.s8_q_rem')
    ),
    '22023',
    null,
    'create_quiz rejects removed question'
);

select throws_ok(
    $$select public.create_quiz('Zero Q Quiz', '22222222-2222-2222-2222-222222222801'::uuid, null, false, false, null, '{}'::uuid[])$$,
    '22023',
    null,
    'create_quiz rejects 0 questions'
);

select throws_ok(
    format(
        $$select public.create_quiz('101 Q Quiz', '22222222-2222-2222-2222-222222222801'::uuid, null, false, false, null, array_fill(%L::uuid, array[101]))$$,
        current_setting('test.s8_q1')
    ),
    '22023',
    null,
    'create_quiz rejects 101 questions'
);

select throws_ok(
    format(
        $$select public.create_quiz('Dup Q Quiz', '22222222-2222-2222-2222-222222222801'::uuid, null, false, false, null, array[%L::uuid, %L::uuid])$$,
        current_setting('test.s8_q1'),
        current_setting('test.s8_q1')
    ),
    '22023',
    null,
    'create_quiz rejects duplicate question IDs'
);

select throws_ok(
    format(
        $$select public.create_quiz('AB', '22222222-2222-2222-2222-222222222801'::uuid, null, false, false, null, array[%L::uuid])$$,
        current_setting('test.s8_q1')
    ),
    '22023',
    null,
    'create_quiz rejects title shorter than 3 characters'
);

-- 9. Create valid open draft quiz and verify position order
reset role;
do $$
declare
    v_qz jsonb;
begin
    perform set_config(
        'request.jwt.claims',
        '{"sub":"11111111-1111-1111-1111-111111111803","role":"authenticated"}',
        true
    );
    set local role authenticated;

    v_qz := public.create_quiz(
        '  Sorting Practice  ',
        '22222222-2222-2222-2222-222222222801'::uuid,
        '22222222-2222-2222-2222-222222222811'::uuid,
        true,
        false,
        3,
        array[
            current_setting('test.s8_q2')::uuid,
            current_setting('test.s8_q1')::uuid
        ]
    );
    perform set_config('test.s8_quiz1', v_qz ->> 'id', true);
end $$;

set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111803","role":"authenticated"}',
    true
);

select is(
    (
        select qz.title || '|' || qz.kind::text || '|' || qz.status::text || '|' ||
               (select string_agg(qq.question_id::text, ',' order by qq.position asc)
                from public.quiz_quiz_questions qq where qq.quiz_id = qz.id)
        from public.quizzes qz
        where qz.id = current_setting('test.s8_quiz1')::uuid
    ),
    'Sorting Practice|open|draft|' || current_setting('test.s8_q2') || ',' || current_setting('test.s8_q1'),
    'create_quiz trims title, sets kind=open status=draft, and preserves question order'
);

-- 10. Other faculty cannot update, change status, or delete fac1's quiz
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111804","role":"authenticated"}',
    true
);
select throws_ok(
    format(
        $$select public.update_quiz(%L::uuid, 'Hijack', '22222222-2222-2222-2222-222222222801'::uuid, null, false, false, null, array[%L::uuid])$$,
        current_setting('test.s8_quiz1'),
        current_setting('test.s8_q1')
    ),
    '42501',
    null,
    'Other faculty cannot update another faculty quiz'
);
select throws_ok(
    format($$select public.set_quiz_status(%L::uuid, 'published'::public.quiz_status)$$, current_setting('test.s8_quiz1')),
    '42501',
    null,
    'Other faculty cannot change status on another faculty quiz'
);
select throws_ok(
    format($$select public.delete_quiz(%L::uuid)$$, current_setting('test.s8_quiz1')),
    '42501',
    null,
    'Other faculty cannot delete another faculty quiz'
);

-- 12. Empty draft fixture cannot be published
reset role;
insert into public.quizzes (id, title, subject_id, kind, status, created_by)
values (
    '33333333-3333-3333-3333-333333333899',
    'Empty Draft Fixture',
    '22222222-2222-2222-2222-222222222801',
    'open',
    'draft',
    '11111111-1111-1111-1111-111111111803'
);

set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111803","role":"authenticated"}',
    true
);
select throws_ok(
    $$select public.set_quiz_status('33333333-3333-3333-3333-333333333899'::uuid, 'published'::public.quiz_status)$$,
    '22023',
    null,
    'set_quiz_status rejects publishing a quiz with 0 questions'
);

-- 13-15. Status transitions: draft -> published -> archived -> published
select is(
    (public.set_quiz_status(current_setting('test.s8_quiz1')::uuid, 'published'::public.quiz_status) ->> 'status'),
    'published',
    'draft -> published succeeds when quiz has at least 1 question'
);
select is(
    (public.set_quiz_status(current_setting('test.s8_quiz1')::uuid, 'archived'::public.quiz_status) ->> 'status'),
    'archived',
    'published -> archived succeeds'
);
select is(
    (public.set_quiz_status(current_setting('test.s8_quiz1')::uuid, 'published'::public.quiz_status) ->> 'status'),
    'published',
    'archived -> published succeeds'
);

-- 16. Published quiz cannot be deleted
select throws_ok(
    format($$select public.delete_quiz(%L::uuid)$$, current_setting('test.s8_quiz1')),
    '22023',
    null,
    'delete_quiz rejects published quiz'
);

-- 17-18. remove_question blocked for faculty when question is in published quiz; admin allowed
select throws_ok(
    format($$select public.remove_question(%L::uuid)$$, current_setting('test.s8_q1')),
    '42501',
    'Cannot remove question because it is used in a published quiz',
    'Faculty cannot remove a question used in a published quiz'
);

select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111805","role":"authenticated"}',
    true
);
select is(
    (public.remove_question(current_setting('test.s8_q2')::uuid) ->> 'removed')::boolean,
    true,
    'Admin can remove a question even if it is used in a published quiz'
);

-- 19-20. Insert fixture attempt -> question set is locked, title/toggles remain editable
reset role;
insert into public.quiz_attempts (id, quiz_id, user_id, total, status)
values (
    '44444444-4444-4444-4444-444444444801',
    current_setting('test.s8_quiz1')::uuid,
    '11111111-1111-1111-1111-111111111801',
    2,
    'submitted'
);

set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111803","role":"authenticated"}',
    true
);
select throws_ok(
    format(
        $$select public.update_quiz(%L::uuid, 'Sorting Practice', '22222222-2222-2222-2222-222222222801'::uuid, null, false, false, null, array[%L::uuid, %L::uuid, %L::uuid])$$,
        current_setting('test.s8_quiz1'),
        current_setting('test.s8_q2'),
        current_setting('test.s8_q1'),
        current_setting('test.s8_q3')
    ),
    '22023',
    null,
    'update_quiz rejects changing question set once an attempt exists'
);

select is(
    (
        public.update_quiz(
            current_setting('test.s8_quiz1')::uuid,
            'Sorting Practice v2',
            '22222222-2222-2222-2222-222222222801'::uuid,
            '22222222-2222-2222-2222-222222222811'::uuid,
            false,
            true,
            5,
            array[
                current_setting('test.s8_q2')::uuid,
                current_setting('test.s8_q1')::uuid
            ]
        ) ->> 'title'
    ),
    'Sorting Practice v2',
    'update_quiz allows changing title and toggles when question set is unchanged after attempt'
);

-- 21. Draft with a fixture attempt cannot be deleted; empty draft without attempts CAN be deleted
reset role;
insert into public.quiz_attempts (id, quiz_id, user_id, total, status)
values (
    '44444444-4444-4444-4444-444444444802',
    '33333333-3333-3333-3333-333333333899',
    '11111111-1111-1111-1111-111111111801',
    0,
    'submitted'
);

set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111803","role":"authenticated"}',
    true
);
select throws_ok(
    $$select public.delete_quiz('33333333-3333-3333-3333-333333333899'::uuid)$$,
    '22023',
    null,
    'delete_quiz rejects draft that has attempts'
);

-- Create clean draft without attempts and delete it
reset role;
do $$
declare
    v_draft jsonb;
begin
    perform set_config(
        'request.jwt.claims',
        '{"sub":"11111111-1111-1111-1111-111111111803","role":"authenticated"}',
        true
    );
    set local role authenticated;
    v_draft := public.create_quiz(
        'Temp Deletable Draft',
        '22222222-2222-2222-2222-222222222801'::uuid,
        null,
        false,
        false,
        null,
        array[current_setting('test.s8_q3')::uuid]
    );
    perform set_config('test.s8_draft_del', v_draft ->> 'id', true);
end $$;

set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111803","role":"authenticated"}',
    true
);
select is(
    (public.delete_quiz(current_setting('test.s8_draft_del')::uuid) ->> 'deleted')::boolean,
    true,
    'delete_quiz succeeds on a draft with zero attempts'
);

-- 23-26. Direct INSERT, UPDATE, DELETE on quizzes and quiz_quiz_questions denied even for admin
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111805","role":"authenticated"}',
    true
);
select throws_ok(
    $$insert into public.quizzes (title, subject_id, kind, status, created_by) values ('Direct Bypass', '22222222-2222-2222-2222-222222222801', 'open', 'draft', '11111111-1111-1111-1111-111111111805')$$,
    '42501',
    null,
    'Direct INSERT on quizzes is denied for authenticated'
);
select throws_ok(
    format($$update public.quizzes set title = 'Direct' where id = %L::uuid$$, current_setting('test.s8_quiz1')),
    '42501',
    null,
    'Direct UPDATE on quizzes is denied for authenticated'
);
select throws_ok(
    format($$delete from public.quizzes where id = %L::uuid$$, current_setting('test.s8_quiz1')),
    '42501',
    null,
    'Direct DELETE on quizzes is denied for authenticated'
);
select throws_ok(
    format($$insert into public.quiz_quiz_questions (quiz_id, question_id, position) values (%L::uuid, %L::uuid, 9)$$, current_setting('test.s8_quiz1'), current_setting('test.s8_q3')),
    '42501',
    null,
    'Direct INSERT on quiz_quiz_questions is denied for authenticated'
);

-- 27. Security definer & empty search_path verification for the 4 new RPCs
select is(
    (
        select count(*)::integer
        from pg_proc p
        where p.pronamespace = 'public'::regnamespace
          and p.proname = any(array['create_quiz', 'update_quiz', 'set_quiz_status', 'delete_quiz'])
          and p.prosecdef = true
          and exists (select 1 from unnest(p.proconfig) c where c in ('search_path=', 'search_path=""'))
          and not has_function_privilege('public', p.oid, 'EXECUTE')
          and not has_function_privilege('anon', p.oid, 'EXECUTE')
          and has_function_privilege('authenticated', p.oid, 'EXECUTE')
    ),
    4,
    'All 4 quiz builder RPCs are security definer with empty search_path and authenticated-only execute'
);

reset role;
select * from finish();
rollback;
