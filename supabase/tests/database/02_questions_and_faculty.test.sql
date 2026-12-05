-- Test 02: Faculty approval flow, pending faculty restrictions, and atomic create/update_question.
begin;
set local search_path = public, extensions, pgtap;

select plan(22);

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

select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111201', 'pendingfac@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111202', 'otherfac@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111203', 'admin@college.edu');

update public.profiles
set role = 'admin', status = 'active', name = 'HOD Admin'
where id = '11111111-1111-1111-1111-111111111203';

update public.profiles
set role = 'faculty', status = 'active', name = 'Other Faculty', department = 'ECE'
where id = '11111111-1111-1111-1111-111111111202';

insert into public.subjects (id, branch, year, semester, name, created_by)
values ('22222222-2222-2222-2222-222222222211', 'CSE', 3, 5, 'Operating Systems', '11111111-1111-1111-1111-111111111202');

-- 1. User requests faculty access -> role='faculty', status='pending'.
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111201","role":"authenticated"}',
    true
);

select is(
    (select (r.role::text || ':' || r.status::text) from public.request_faculty('Prof Pending', 'CSE') as r),
    'faculty:pending',
    'request_faculty sets role=faculty and status=pending'
);

-- 2. Pending faculty cannot approve themselves.
select throws_ok(
    $$select public.review_faculty('11111111-1111-1111-1111-111111111201'::uuid, true)$$,
    '42501',
    null,
    'Pending faculty cannot approve themselves'
);

-- 3. Pending faculty cannot create subjects (RLS blocks insert).
select throws_ok(
    $$insert into public.subjects (branch, year, semester, name, created_by) values ('CSE', 3, 5, 'Compilers', '11111111-1111-1111-1111-111111111201')$$,
    '42501',
    null,
    'Pending faculty cannot create subjects'
);

-- 4. Pending faculty cannot create questions via create_question RPC.
select throws_ok(
    $$select public.create_question(
        '22222222-2222-2222-2222-222222222211'::uuid,
        null,
        'What is a deadlock?',
        '[{"body":"Circular wait"},{"body":"Paging"}]'::jsonb,
        array[0]
    )$$,
    '42501',
    null,
    'Pending faculty cannot call create_question'
);

-- 5. Pending faculty cannot insert into quiz_questions or quizzes directly.
select throws_ok(
    $$insert into public.quiz_questions (subject_id, body, created_by) values ('22222222-2222-2222-2222-222222222211', 'Direct bypass', '11111111-1111-1111-1111-111111111201')$$,
    '42501',
    null,
    'Pending faculty cannot insert quiz_questions directly'
);
select throws_ok(
    $$insert into public.quizzes (title, subject_id, kind, status, created_by) values ('Pending Quiz', '22222222-2222-2222-2222-222222222211', 'open', 'draft', '11111111-1111-1111-1111-111111111201')$$,
    '42501',
    null,
    'Pending faculty cannot create quizzes'
);

-- 6. Admin rejects then user re-requests, then admin approves.
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111203","role":"authenticated"}',
    true
);
select is(
    (public.review_faculty('11111111-1111-1111-1111-111111111201'::uuid, false)).status::text,
    'rejected',
    'Admin can reject a pending faculty request'
);

-- Rejected faculty still cannot create questions.
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111201","role":"authenticated"}',
    true
);
select throws_ok(
    $$select public.create_question(
        '22222222-2222-2222-2222-222222222211'::uuid,
        null,
        'Rejected test?',
        '[{"body":"A"},{"body":"B"}]'::jsonb,
        array[0]
    )$$,
    '42501',
    null,
    'Rejected faculty cannot create questions'
);
select throws_ok(
    $$insert into public.subjects (branch, year, semester, name, created_by) values ('CSE', 3, 5, 'Rejected Subject', '11111111-1111-1111-1111-111111111201')$$,
    '42501',
    null,
    'Rejected faculty cannot create subjects'
);
select throws_ok(
    $$insert into public.quizzes (title, subject_id, kind, status, created_by) values ('Rejected Quiz', '22222222-2222-2222-2222-222222222211', 'open', 'draft', '11111111-1111-1111-1111-111111111201')$$,
    '42501',
    null,
    'Rejected faculty cannot create quizzes'
);

-- Re-request and get approved by admin.
select lives_ok(
    $$select public.request_faculty('Prof Approved', 'CSE')$$,
    'Rejected faculty can re-submit request_faculty'
);

set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111203","role":"authenticated"}',
    true
);
select is(
    (public.review_faculty('11111111-1111-1111-1111-111111111201'::uuid, true)).status::text,
    'active',
    'Admin approves faculty account to active'
);

-- 9. Active faculty can create subject and question atomically, and validation rejects bad input.
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111201","role":"authenticated"}',
    true
);

select lives_ok(
    $$insert into public.subjects (branch, year, semester, name, created_by) values ('CSE', 3, 5, 'Networks', '11111111-1111-1111-1111-111111111201')$$,
    'Approved active faculty can create subjects'
);

select throws_ok(
    $$insert into public.subjects (branch, year, semester, name, created_by) values ('CSE', 5, 5, 'Bad Year', '11111111-1111-1111-1111-111111111201')$$,
    '23514',
    null,
    'subjects rejects year outside 1..4'
);

select throws_ok(
    $$insert into public.subjects (branch, year, semester, name, created_by) values ('CSE', 4, 9, 'Bad Sem', '11111111-1111-1111-1111-111111111201')$$,
    '23514',
    null,
    'subjects rejects semester outside 1..8'
);

select throws_ok(
    $$select public.create_question(
        '22222222-2222-2222-2222-222222222211'::uuid,
        null,
        'Only one option invalid',
        '[{"body":"Only A"}]'::jsonb,
        array[0]
    )$$,
    '22023',
    null,
    'create_question rejects fewer than 2 options'
);

select throws_ok(
    $$select public.create_question(
        '22222222-2222-2222-2222-222222222211'::uuid,
        null,
        'Two correct on single invalid',
        '[{"body":"A"},{"body":"B"}]'::jsonb,
        array[0, 1]
    )$$,
    '22023',
    null,
    'create_question rejects multiple correct options for single-answer question'
);

-- Create valid question and verify update_question works for owner and rejects other faculty.
reset role;
do $$
declare
    v_res jsonb;
    v_qid uuid;
    v_updated jsonb;
begin
    perform set_config(
        'request.jwt.claims',
        '{"sub":"11111111-1111-1111-1111-111111111201","role":"authenticated"}',
        true
    );
    set local role authenticated;

    v_res := public.create_question(
        '22222222-2222-2222-2222-222222222211'::uuid,
        null,
        'Initial OS question',
        '[{"body":"Opt 1"},{"body":"Opt 2"},{"body":"Opt 3"}]'::jsonb,
        array[1],
        'Initial explanation'
    );
    v_qid := (v_res ->> 'id')::uuid;

    v_updated := public.update_question(
        v_qid,
        null,
        'Updated OS question',
        '[{"body":"New 1"},{"body":"New 2"}]'::jsonb,
        array[0],
        'Updated explanation'
    );

    perform set_config('test.created_qid', v_qid::text, true);
    perform set_config('test.updated_body', v_updated ->> 'body', true);
    perform set_config('test.updated_opt_count', jsonb_array_length(v_updated -> 'options')::text, true);
end $$;

select is(
    current_setting('test.updated_body'),
    'Updated OS question',
    'update_question updates question body atomically'
);
select is(
    current_setting('test.updated_opt_count')::integer,
    2,
    'update_question updates options atomically'
);

-- Other faculty cannot edit faculty1's question.
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111202","role":"authenticated"}',
    true
);
select throws_ok(
    format(
        $$select public.update_question(%L::uuid, null, 'Hijacked', '[{"body":"A"},{"body":"B"}]'::jsonb, array[0])$$,
        current_setting('test.created_qid')
    ),
    '42501',
    null,
    'Faculty cannot update another faculty member question'
);

-- Admin can edit and soft-remove any faculty question.
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111203","role":"authenticated"}',
    true
);
select is(
    (public.update_question(
        current_setting('test.created_qid')::uuid,
        null,
        'Admin Edited OS question',
        '[{"body":"Admin 1"},{"body":"Admin 2"}]'::jsonb,
        array[1],
        'Admin explanation'
    ) ->> 'body'),
    'Admin Edited OS question',
    'Active admin can edit any faculty question'
);
select lives_ok(
    format($$update public.quiz_questions set removed = true where id = %L::uuid$$, current_setting('test.created_qid')),
    'Active admin can remove any faculty question'
);

reset role;
select * from finish();
rollback;
