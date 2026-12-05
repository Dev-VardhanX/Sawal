-- Test 01: Auth trigger, profile onboarding, role escalation prevention, and core RLS policies.
begin;
set local search_path = public, extensions;

select plan(28);

-- Helper to create a user in auth.users (fires private.handle_new_user trigger).
create function pg_temp.create_auth_user(p_id uuid, p_email text, p_meta jsonb default '{}'::jsonb)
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
        p_meta,
        now(),
        now()
    );
end;
$$;

-- Create fixtures (2 students, 1 pending faculty, 1 active faculty, 1 admin).
select pg_temp.create_auth_user(
    '11111111-1111-1111-1111-111111111101',
    'student1@college.edu',
    '{"role":"admin"}'::jsonb  -- malicious client signup metadata must be ignored
);
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111102', 'student2@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111103', 'faculty1@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111104', 'admin1@college.edu');

-- Promote admin1 manually (simulating dashboard setup).
update public.profiles
set role = 'admin', status = 'active', name = 'Admin One'
where id = '11111111-1111-1111-1111-111111111104';

-- Promote faculty1 directly as active faculty for fixture setup.
update public.profiles
set role = 'faculty', status = 'active', name = 'Faculty One', department = 'CSE'
where id = '11111111-1111-1111-1111-111111111103';

-- 1-2. Trigger creates student1 with role='student' and status='incomplete', ignoring metadata.
select is(
    (select role::text from public.profiles where id = '11111111-1111-1111-1111-111111111101'),
    'student',
    'Auth trigger assigns role=student even when signup metadata requests admin'
);
select is(
    (select status::text from public.profiles where id = '11111111-1111-1111-1111-111111111101'),
    'incomplete',
    'Auth trigger assigns status=incomplete before onboarding'
);

-- Act as student1: complete_profile succeeds and activates account.
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111101","role":"authenticated"}',
    true
);

select is(
    (public.complete_profile('Alice Student', 'CSE', 2, 'A', '23CS001')).status::text,
    'active',
    'complete_profile sets student1 status to active'
);

-- 4. Student cannot call complete_profile a second time to alter identity fields.
select throws_ok(
    $$select public.complete_profile('Alice Hacked', 'CSE', 2, 'A', '23CS999')$$,
    '42501',
    null,
    'Student cannot modify identity fields after complete_profile'
);

-- 5-6. Student cannot escalate themselves to faculty (active) or admin via review_faculty/set_role or direct UPDATE.
select throws_ok(
    $$select public.review_faculty('11111111-1111-1111-1111-111111111101'::uuid, true)$$,
    '42501',
    null,
    'Student cannot call review_faculty'
);
select throws_ok(
    $$select public.set_role('11111111-1111-1111-1111-111111111101'::uuid, 'admin'::public.user_role)$$,
    '42501',
    null,
    'Student cannot call set_role to become admin'
);

-- 7. Student cannot directly INSERT or UPDATE profiles (RLS blocks).
select throws_ok(
    $$insert into public.profiles (id, role, status) values (gen_random_uuid(), 'admin', 'active')$$,
    '42501',
    null,
    'Student cannot insert into profiles directly'
);

select throws_ok(
    $$update public.profiles set role = 'admin', status = 'rejected', college_roll = '23CS999' where id = '11111111-1111-1111-1111-111111111101'$$,
    '42501',
    null,
    'Student cannot update profiles directly'
);

-- Verify role, status, and college_roll remained unchanged after direct UPDATE attempt.
reset role;
select is(
    (select role::text || ':' || status::text || ':' || college_roll from public.profiles where id = '11111111-1111-1111-1111-111111111101'),
    'student:active:23CS001',
    'Student role, status, and college_roll remain unchanged after direct UPDATE attempt'
);

-- Act as student2: cannot reuse student1 college_roll (even with different case/spaces).
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111102","role":"authenticated"}',
    true
);

select throws_ok(
    $$select public.complete_profile('Bob Student', 'CSE', 2, 'A', ' 23cs001 ')$$,
    '23505',
    null,
    'Student2 cannot reuse an existing college_roll (case-insensitive)'
);

select throws_ok(
    $$select public.complete_profile('Bob Student', 'CSE', 5, 'A', '23CS002')$$,
    '22023',
    null,
    'complete_profile rejects year outside 1..4'
);

select is(
    (public.complete_profile('Bob Student', 'CSE', 2, 'A', '23CS002')).status::text,
    'active',
    'Student2 completes profile with unique college_roll'
);

-- Setup content as faculty1 (subject, active question, removed question, quiz, student2 attempt).
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111103","role":"authenticated"}',
    true
);

insert into public.subjects (id, branch, year, semester, name, created_by)
values ('22222222-2222-2222-2222-222222222201', 'CSE', 2, 4, 'DBMS', '11111111-1111-1111-1111-111111111103');

insert into public.units (id, subject_id, name, position)
values ('22222222-2222-2222-2222-222222222202', '22222222-2222-2222-2222-222222222201', 'Normalization', 0);

select lives_ok(
    $$select public.create_question(
        '22222222-2222-2222-2222-222222222201'::uuid,
        '22222222-2222-2222-2222-222222222202'::uuid,
        'What is 3NF?',
        '[{"body":"Eliminates transitive dependency"},{"body":"No repeating groups"}]'::jsonb,
        array[0],
        '3NF removes transitive functional dependencies.'
    )$$,
    'Active faculty can create an active question'
);

-- Create a second question and mark it removed=true.
reset role;
do $$
declare
    v_res jsonb;
    v_removed_qid uuid;
    v_active_qid uuid;
begin
    perform set_config(
        'request.jwt.claims',
        '{"sub":"11111111-1111-1111-1111-111111111103","role":"authenticated"}',
        true
    );
    set local role authenticated;
    v_res := public.create_question(
        '22222222-2222-2222-2222-222222222201'::uuid,
        '22222222-2222-2222-2222-222222222202'::uuid,
        'Removed question secret?',
        '[{"body":"Opt A"},{"body":"Opt B"}]'::jsonb,
        array[1],
        'Secret explanation'
    );
    v_removed_qid := (v_res ->> 'id')::uuid;
    update public.quiz_questions set removed = true where id = v_removed_qid;

    reset role;
    select id into v_active_qid
    from public.quiz_questions
    where removed = false
    limit 1;

    insert into public.quizzes (id, title, subject_id, kind, status, created_by)
    values (
        '33333333-3333-3333-3333-333333333301',
        'DBMS Practice',
        '22222222-2222-2222-2222-222222222201',
        'open',
        'published',
        '11111111-1111-1111-1111-111111111103'
    );

    insert into public.quiz_quiz_questions (quiz_id, question_id, position)
    values ('33333333-3333-3333-3333-333333333301', v_active_qid, 0);
end $$;

-- Student2 starts an attempt on the open quiz.
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111102","role":"authenticated"}',
    true
);
select lives_ok(
    $$select public.start_attempt('33333333-3333-3333-3333-333333333301'::uuid)$$,
    'Student2 starts an open quiz attempt'
);

-- Now switch to student1 and verify RLS restrictions!
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111101","role":"authenticated"}',
    true
);

-- 12. Student cannot read quiz_answer_keys.
select is_empty(
    $$select * from public.quiz_answer_keys$$,
    'Student1 sees zero rows in quiz_answer_keys'
);

-- 13. Student cannot read removed questions.
select is_empty(
    $$select * from public.quiz_questions where removed = true$$,
    'Student1 sees zero removed questions'
);

-- 14. Student cannot read options of removed questions.
select is_empty(
    $$select o.* from public.quiz_options o join public.quiz_questions q on q.id = o.question_id where q.removed = true$$,
    'Student1 cannot read options of removed questions'
);

-- 15. Student1 cannot read student2's attempt or attempt_questions.
select is_empty(
    $$select * from public.quiz_attempts where user_id = '11111111-1111-1111-1111-111111111102'::uuid$$,
    'Student1 cannot read student2 attempts'
);
select is_empty(
    $$select * from public.quiz_attempt_questions$$,
    'Student1 cannot read student2 quiz_attempt_questions'
);

-- 17-18. Student1 cannot insert or update quiz_attempts directly.
select throws_ok(
    $$insert into public.quiz_attempts (quiz_id, user_id, total, status) values ('33333333-3333-3333-3333-333333333301', '11111111-1111-1111-1111-111111111101', 1, 'submitted')$$,
    '42501',
    null,
    'Student1 cannot insert quiz_attempts directly'
);
select throws_ok(
    $$insert into public.quiz_attempt_questions (attempt_id, question_id, position, option_order) values (gen_random_uuid(), gen_random_uuid(), 0, array[gen_random_uuid(), gen_random_uuid()])$$,
    '42501',
    null,
    'Student1 cannot insert quiz_attempt_questions directly'
);

-- Verify direct UPDATE on own attempt does not mutate score/status (and check via start_attempt + update).
select lives_ok(
    $$select public.start_attempt('33333333-3333-3333-3333-333333333301'::uuid)$$,
    'Student1 starts own open quiz attempt'
);
select throws_ok(
    $$update public.quiz_attempts set score = 999, counts_for_leaderboard = true, status = 'submitted' where user_id = '11111111-1111-1111-1111-111111111101'$$,
    '42501',
    null,
    'Student1 cannot update quiz_attempts directly'
);
select throws_ok(
    $$delete from public.quiz_attempts where user_id = '11111111-1111-1111-1111-111111111101'$$,
    '42501',
    null,
    'Student1 cannot delete quiz_attempts directly'
);
select throws_ok(
    $$update public.quiz_attempt_questions set is_correct = true, selected_option_ids = array[gen_random_uuid()] where attempt_id in (select id from public.quiz_attempts where user_id = '11111111-1111-1111-1111-111111111101')$$,
    '42501',
    null,
    'Student1 cannot update quiz_attempt_questions directly'
);
select throws_ok(
    $$delete from public.quiz_attempt_questions where attempt_id in (select id from public.quiz_attempts where user_id = '11111111-1111-1111-1111-111111111101')$$,
    '42501',
    null,
    'Student1 cannot delete quiz_attempt_questions directly'
);

reset role;
select is(
    (select status::text from public.quiz_attempts where user_id = '11111111-1111-1111-1111-111111111101'),
    'in_progress',
    'Direct UPDATE/DELETE by student on quiz_attempts cannot mutate or delete attempt'
);
select is(
    (select count(*)::integer from public.quiz_attempt_questions aq join public.quiz_attempts a on a.id = aq.attempt_id where a.user_id = '11111111-1111-1111-1111-111111111101' and aq.is_correct is null),
    1,
    'Direct UPDATE/DELETE by student on quiz_attempt_questions cannot mutate or delete rows'
);

select * from finish();
rollback;
