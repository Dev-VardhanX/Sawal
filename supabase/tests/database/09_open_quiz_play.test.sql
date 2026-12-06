-- Test 09: S7 open quiz play: closed gap (a) staff-only direct question/option SELECT,
--          start_attempt/resume/max_attempts, attempt-bound check_answer + live leak guard,
--          get_attempt_review (including removed questions), and list_my_attempts.
begin;
set local search_path = public, extensions;

select plan(27);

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

-- Seed student1, student2, active faculty, admin
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111901', 's9_stu1@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111902', 's9_stu2@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111903', 's9_fac@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111904', 's9_admin@college.edu');

update public.profiles
set role = 'student', status = 'active', name = 'S9 Stu1', branch = 'CSE', year = 2, section = 'A', college_roll = 'S9-001'
where id = '11111111-1111-1111-1111-111111111901';

update public.profiles
set role = 'student', status = 'active', name = 'S9 Stu2', branch = 'CSE', year = 2, section = 'A', college_roll = 'S9-002'
where id = '11111111-1111-1111-1111-111111111902';

update public.profiles
set role = 'faculty', status = 'active', name = 'S9 Fac', department = 'CSE'
where id = '11111111-1111-1111-1111-111111111903';

update public.profiles
set role = 'admin', status = 'active', name = 'S9 Admin'
where id = '11111111-1111-1111-1111-111111111904';

insert into public.subjects (id, branch, year, semester, name, created_by)
values ('22222222-2222-2222-2222-222222222901', 'CSE', 2, 3, 'Databases S9', '11111111-1111-1111-1111-111111111903');

do $$
declare
    v_q1 jsonb;
    v_q2 jsonb;
    v_q_other jsonb;
    v_qz jsonb;
begin
    perform set_config(
        'request.jwt.claims',
        '{"sub":"11111111-1111-1111-1111-111111111903","role":"authenticated"}',
        true
    );
    set local role authenticated;

    v_q1 := public.create_question(
        '22222222-2222-2222-2222-222222222901'::uuid,
        null,
        'What does ACID stand for?',
        '[{"body":"Atomicity Consistency Isolation Durability"},{"body":"Access Control Index Data"}]'::jsonb,
        array[0],
        'ACID guarantees reliable DB transactions'
    );
    v_q2 := public.create_question(
        '22222222-2222-2222-2222-222222222901'::uuid,
        null,
        'Primary key allows nulls?',
        '[{"body":"Yes"},{"body":"No"}]'::jsonb,
        array[1],
        'Primary keys must be unique and not null'
    );
    v_q_other := public.create_question(
        '22222222-2222-2222-2222-222222222901'::uuid,
        null,
        'Unassigned question?',
        '[{"body":"True"},{"body":"False"}]'::jsonb,
        array[0]
    );

    v_qz := public.create_quiz(
        'DB Basics Open Quiz',
        '22222222-2222-2222-2222-222222222901'::uuid,
        null,
        false,
        false,
        2,
        array[(v_q1 ->> 'id')::uuid, (v_q2 ->> 'id')::uuid]
    );
    perform public.set_quiz_status((v_qz ->> 'id')::uuid, 'published'::public.quiz_status);

    perform set_config('test.s9_q1', v_q1 ->> 'id', true);
    perform set_config('test.s9_q1_correct', v_q1 -> 'correct_option_ids' ->> 0, true);
    perform set_config('test.s9_q2', v_q2 ->> 'id', true);
    perform set_config('test.s9_q2_correct', v_q2 -> 'correct_option_ids' ->> 0, true);
    perform set_config('test.s9_q2_wrong', v_q2 -> 'options' -> 0 ->> 'id', true);
    perform set_config('test.s9_q_other', v_q_other ->> 'id', true);
    perform set_config('test.s9_q_other_opt', v_q_other -> 'options' -> 0 ->> 'id', true);
    perform set_config('test.s9_quiz', v_qz ->> 'id', true);
end $$;

-- 1-2. Student cannot SELECT quiz_questions or quiz_options directly
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111901","role":"authenticated"}',
    true
);
select is_empty(
    $$select * from public.quiz_questions$$,
    'Student cannot SELECT quiz_questions directly (Gap A closed)'
);
select is_empty(
    $$select * from public.quiz_options$$,
    'Student cannot SELECT quiz_options directly (Gap A closed)'
);
select is(
    (
        select count(*)::integer
        from public.quiz_quiz_questions
        where quiz_id = current_setting('test.s9_quiz')::uuid
    ),
    2,
    'Student can SELECT quiz_quiz_questions links for published active questions'
);

-- 3. Staff (active faculty) CAN SELECT quiz_questions and quiz_options directly
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111903","role":"authenticated"}',
    true
);
select ok(
    (select count(*) >= 3 from public.quiz_questions)
    and (select count(*) >= 6 from public.quiz_options),
    'Active faculty can SELECT quiz_questions and quiz_options directly'
);

-- 4-5. Student1 starts attempt -> no answer keys/explanations leaked; save_answer + resume preserves state
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111901","role":"authenticated"}',
    true
);
reset role;
do $$
declare
    v_start jsonb;
    v_resume jsonb;
begin
    perform set_config(
        'request.jwt.claims',
        '{"sub":"11111111-1111-1111-1111-111111111901","role":"authenticated"}',
        true
    );
    set local role authenticated;

    v_start := public.start_attempt(current_setting('test.s9_quiz')::uuid);
    perform set_config('test.s9_att1', v_start -> 'attempt' ->> 'id', true);
    perform set_config(
        'test.s9_has_key',
        (((v_start -> 'questions' -> 0) ? 'correct_option_ids') or ((v_start -> 'questions' -> 0) ? 'explanation'))::text,
        true
    );
    perform set_config('test.s9_opts_init', (v_start -> 'questions' -> 0 -> 'options')::text, true);

    perform public.save_answer(
        current_setting('test.s9_att1')::uuid,
        current_setting('test.s9_q1')::uuid,
        array[current_setting('test.s9_q1_correct')::uuid]
    );

    v_resume := public.start_attempt(current_setting('test.s9_quiz')::uuid);
    perform set_config('test.s9_att1_resume', v_resume -> 'attempt' ->> 'id', true);
    perform set_config('test.s9_opts_resume', (v_resume -> 'questions' -> 0 -> 'options')::text, true);
    perform set_config('test.s9_saved_q1', v_resume -> 'questions' -> 0 -> 'selected_option_ids' ->> 0, true);
end $$;

set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111901","role":"authenticated"}',
    true
);

select is(current_setting('test.s9_has_key'), 'false', 'start_attempt payload contains no correct_option_ids or explanation');
select is(current_setting('test.s9_att1_resume'), current_setting('test.s9_att1'), 'start_attempt resumes existing in_progress attempt');
select is(current_setting('test.s9_opts_resume'), current_setting('test.s9_opts_init'), 'Resume preserves exact option order');
select is(current_setting('test.s9_saved_q1'), current_setting('test.s9_q1_correct'), 'Resume returns saved answer');

-- 6. check_answer denied for another student's attempt
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111902","role":"authenticated"}',
    true
);
select throws_ok(
    format(
        $$select public.check_answer(%L::uuid, %L::uuid, %L::uuid)$$,
        current_setting('test.s9_att1'),
        current_setting('test.s9_q1'),
        current_setting('test.s9_q1_correct')
    ),
    '42501',
    null,
    'check_answer denied for another student attempt'
);

-- 7. check_answer denied for a question not in the attempt
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111901","role":"authenticated"}',
    true
);
select throws_ok(
    format(
        $$select public.check_answer(%L::uuid, %L::uuid, %L::uuid)$$,
        current_setting('test.s9_att1'),
        current_setting('test.s9_q_other'),
        current_setting('test.s9_q_other_opt')
    ),
    'P0002',
    null,
    'check_answer denied for a question not in the attempt'
);

-- 8. check_answer succeeds on open quiz attempt and returns correctness + explanation without saving
select is(
    (
        select (r ->> 'is_correct') || '|' || (r ->> 'explanation')
        from (
            select public.check_answer(
                current_setting('test.s9_att1')::uuid,
                current_setting('test.s9_q2')::uuid,
                current_setting('test.s9_q2_wrong')::uuid
            ) as r
        ) t
    ),
    'false|Primary keys must be unique and not null',
    'check_answer works on open quiz attempt and returns is_correct and explanation'
);

-- Verify check_answer recorded nothing on q2
reset role;
select is(
    (select cardinality(selected_option_ids) from public.quiz_attempt_questions where attempt_id = current_setting('test.s9_att1')::uuid and question_id = current_setting('test.s9_q2')::uuid),
    0,
    'check_answer records nothing into quiz_attempt_questions'
);

-- 9. Insert an unended published LIVE quiz fixture sharing s9_q2 -> check_answer must now deny!
insert into public.quizzes (
    id, title, subject_id, kind, total_time_sec, starts_at, ends_at, status, created_by
)
values (
    '33333333-3333-3333-3333-333333333999',
    'Active Live Quiz Leak Guard',
    '22222222-2222-2222-2222-222222222901',
    'live',
    300,
    now() - interval '5 minutes',
    now() + interval '25 minutes',
    'published',
    '11111111-1111-1111-1111-111111111903'
);
insert into public.quiz_quiz_questions (quiz_id, question_id, position)
values ('33333333-3333-3333-3333-333333333999', current_setting('test.s9_q2')::uuid, 0);

set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111901","role":"authenticated"}',
    true
);
select throws_ok(
    format(
        $$select public.check_answer(%L::uuid, %L::uuid, %L::uuid)$$,
        current_setting('test.s9_att1'),
        current_setting('test.s9_q2'),
        current_setting('test.s9_q2_correct')
    ),
    '42501',
    null,
    'check_answer denies a question belonging to an unended published live quiz even via an open quiz attempt'
);

-- End the live fixture quiz before testing review/submit cleanly
reset role;
update public.quizzes set starts_at = now() - interval '10 minutes', ends_at = now() - interval '1 minute' where id = '33333333-3333-3333-3333-333333333999';

-- 10. get_attempt_review denied while attempt is still in_progress
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111901","role":"authenticated"}',
    true
);
select throws_ok(
    format($$select public.get_attempt_review(%L::uuid)$$, current_setting('test.s9_att1')),
    '22023',
    null,
    'get_attempt_review denied before submit'
);

-- 11. Submit attempt #1 (q1 correct, q2 unanswered -> score 1/2)
select is(
    (
        select (r ->> 'status') || '|' || (r ->> 'score') || '|' || (r ->> 'total')
        from (select public.submit_attempt(current_setting('test.s9_att1')::uuid) as r) t
    ),
    'submitted|1|2',
    'submit_attempt grades open attempt on server'
);

-- 12. check_answer denied on submitted attempt
select throws_ok(
    format(
        $$select public.check_answer(%L::uuid, %L::uuid, %L::uuid)$$,
        current_setting('test.s9_att1'),
        current_setting('test.s9_q1'),
        current_setting('test.s9_q1_correct')
    ),
    '22023',
    null,
    'check_answer denied on a submitted attempt'
);

-- 13. max_attempts = 2 enforced: 2nd attempt allowed, 3rd attempt rejected
reset role;
do $$
declare
    v_att2 jsonb;
begin
    perform set_config(
        'request.jwt.claims',
        '{"sub":"11111111-1111-1111-1111-111111111901","role":"authenticated"}',
        true
    );
    set local role authenticated;
    v_att2 := public.start_attempt(current_setting('test.s9_quiz')::uuid);
    perform public.submit_attempt((v_att2 -> 'attempt' ->> 'id')::uuid);
end $$;

set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111901","role":"authenticated"}',
    true
);
select throws_ok(
    format($$select public.start_attempt(%L::uuid)$$, current_setting('test.s9_quiz')),
    '22023',
    'Maximum attempts reached for this quiz',
    'start_attempt enforces max_attempts on open quizzes'
);

-- 14. get_attempt_review denied for another student
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111902","role":"authenticated"}',
    true
);
select throws_ok(
    format($$select public.get_attempt_review(%L::uuid)$$, current_setting('test.s9_att1')),
    '42501',
    null,
    'get_attempt_review denied for another user'
);

-- 15. Owner gets full attempt review in saved order
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111901","role":"authenticated"}',
    true
);
select is(
    (
        select (jsonb_array_length(r -> 'questions'))::text || '|' ||
               (r -> 'questions' -> 0 ->> 'is_correct') || '|' ||
               (r -> 'questions' -> 1 ->> 'is_correct') || '|' ||
               (r -> 'questions' -> 1 -> 'correct_option_ids' ->> 0)
        from (select public.get_attempt_review(current_setting('test.s9_att1')::uuid) as r) t
    ),
    '2|true|false|' || current_setting('test.s9_q2_correct'),
    'get_attempt_review returns ordered questions, is_correct, and answer keys for owner'
);

-- 16. Admin removes s9_q1 (and archives quiz) -> review and history still work!
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111904","role":"authenticated"}',
    true
);
select lives_ok(
    format($$select public.remove_question(%L::uuid)$$, current_setting('test.s9_q1')),
    'Admin removes question used in completed quiz'
);

select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111901","role":"authenticated"}',
    true
);
select is(
    (
        select count(*)::integer
        from public.quiz_quiz_questions
        where quiz_id = current_setting('test.s9_quiz')::uuid
    ),
    1,
    'Student sees only remaining active question count after a question is removed'
);

select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111904","role":"authenticated"}',
    true
);
select lives_ok(
    format($$select public.set_quiz_status(%L::uuid, 'archived'::public.quiz_status)$$, current_setting('test.s9_quiz')),
    'Admin archives quiz'
);

select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111901","role":"authenticated"}',
    true
);
select is(
    (
        select (jsonb_array_length(r -> 'questions'))::text || '|' ||
               (r -> 'questions' -> 0 ->> 'body') || '|' ||
               (r -> 'questions' -> 0 ->> 'removed')
        from (select public.get_attempt_review(current_setting('test.s9_att1')::uuid) as r) t
    ),
    '2|What does ACID stand for?|true',
    'get_attempt_review still shows removed questions on past attempts'
);

-- 17-18. list_my_attempts shows only caller's attempts (including archived quiz)
select is(
    jsonb_array_length(public.list_my_attempts()),
    2,
    'list_my_attempts returns only caller attempts (even after quiz archived)'
);

select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111902","role":"authenticated"}',
    true
);
select is(
    jsonb_array_length(public.list_my_attempts()),
    0,
    'list_my_attempts returns 0 rows for student with no attempts'
);

-- 19. No check_answer overload; new S7 RPCs are security definer with empty search_path and authenticated-only execute
select is(
    (
        select count(*)::integer
        from pg_proc p
        where p.pronamespace = 'public'::regnamespace
          and p.proname = 'check_answer'
    ),
    1,
    'check_answer exists with a single signature and no overloads'
);
select is(
    (
        select count(*)::integer
        from pg_proc p
        where p.pronamespace = 'public'::regnamespace
          and p.proname = any(array['check_answer', 'get_attempt_review', 'list_my_attempts'])
          and p.prosecdef = true
          and exists (select 1 from unnest(p.proconfig) c where c in ('search_path=', 'search_path=""'))
          and not has_function_privilege('public', p.oid, 'EXECUTE')
          and not has_function_privilege('anon', p.oid, 'EXECUTE')
          and has_function_privilege('authenticated', p.oid, 'EXECUTE')
    ),
    3,
    'All 3 S7 RPCs are security definer with empty search_path and authenticated-only execute'
);

reset role;
select * from finish();
rollback;
