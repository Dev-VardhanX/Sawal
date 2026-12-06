-- Test 03: start_attempt (live/grace/replay/resume), save_answer, timers, log_violation, submit_attempt, check_answer.
begin;
set local search_path = public, extensions;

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

-- Users: 3 active students + 1 active faculty.
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111301', 's1@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111302', 's2@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111303', 's3@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111304', 'fac@college.edu');

update public.profiles
set role = 'faculty', status = 'active', name = 'Faculty Tester', department = 'CSE'
where id = '11111111-1111-1111-1111-111111111304';

update public.profiles
set role = 'student', status = 'active', name = 'Student One', branch = 'CSE', year = 2, section = 'A', college_roll = 'R301'
where id = '11111111-1111-1111-1111-111111111301';

update public.profiles
set role = 'student', status = 'active', name = 'Student Two', branch = 'CSE', year = 2, section = 'A', college_roll = 'R302'
where id = '11111111-1111-1111-1111-111111111302';

update public.profiles
set role = 'student', status = 'active', name = 'Student Three', branch = 'CSE', year = 2, section = 'A', college_roll = 'R303'
where id = '11111111-1111-1111-1111-111111111303';

-- Subject & two questions created by faculty.
insert into public.subjects (id, branch, year, semester, name, created_by)
values ('22222222-2222-2222-2222-222222222301', 'CSE', 2, 4, 'Algorithms', '11111111-1111-1111-1111-111111111304');

do $$
declare
    v_q1 jsonb;
    v_q2 jsonb;
begin
    perform set_config(
        'request.jwt.claims',
        '{"sub":"11111111-1111-1111-1111-111111111304","role":"authenticated"}',
        true
    );
    set local role authenticated;

    v_q1 := public.create_question(
        '22222222-2222-2222-2222-222222222301'::uuid,
        null,
        'Time complexity of binary search?',
        '[{"body":"O(log n)"},{"body":"O(n^2)"},{"body":"O(1)"}]'::jsonb,
        array[0],
        'Binary search halves the search space each step.'
    );

    v_q2 := public.create_question(
        '22222222-2222-2222-2222-222222222301'::uuid,
        null,
        'Open-quiz-only question?',
        '[{"body":"Wrong"},{"body":"Right"}]'::jsonb,
        array[1],
        'Open quiz explanation.'
    );

    reset role;
    perform set_config('test.q1_id', v_q1 ->> 'id', true);
    perform set_config('test.q1_correct_opt', (v_q1 -> 'correct_option_ids' ->> 0), true);
    perform set_config('test.q2_id', v_q2 ->> 'id', true);
    perform set_config('test.q2_correct_opt', (v_q2 -> 'correct_option_ids' ->> 0), true);
end $$;

-- Live Quiz A: started 2 mins ago, ends in 20 mins, grace = 5 mins (within grace!).
insert into public.quizzes (
    id, title, subject_id, kind, total_time_sec, shuffle_options, max_violations,
    starts_at, ends_at, grace_minutes, status, created_by
)
values (
    '33333333-3333-3333-3333-333333333311',
    'Live Quiz Grace Test',
    '22222222-2222-2222-2222-222222222301',
    'live',
    60,
    true,
    2,
    now() - interval '2 minutes',
    now() + interval '20 minutes',
    5,
    'published',
    '11111111-1111-1111-1111-111111111304'
);

insert into public.quiz_quiz_questions (quiz_id, question_id, position)
values ('33333333-3333-3333-3333-333333333311', current_setting('test.q1_id')::uuid, 0);

-- Open Quiz B: uses q2 only.
insert into public.quizzes (
    id, title, subject_id, kind, status, created_by
)
values (
    '33333333-3333-3333-3333-333333333312',
    'Open Quiz Check Test',
    '22222222-2222-2222-2222-222222222301',
    'open',
    'published',
    '11111111-1111-1111-1111-111111111304'
);

insert into public.quiz_quiz_questions (quiz_id, question_id, position)
values ('33333333-3333-3333-3333-333333333312', current_setting('test.q2_id')::uuid, 0);

-- 1-5. Student1 starts Live Quiz A inside grace window, saves answer, resumes, and payload omits answer keys.
do $$
declare
    v_start1 jsonb;
    v_start2 jsonb;
begin
    perform set_config(
        'request.jwt.claims',
        '{"sub":"11111111-1111-1111-1111-111111111301","role":"authenticated"}',
        true
    );
    set local role authenticated;

    v_start1 := public.start_attempt('33333333-3333-3333-3333-333333333311'::uuid);
    perform public.save_answer(
        (v_start1 -> 'attempt' ->> 'id')::uuid,
        current_setting('test.q1_id')::uuid,
        array[current_setting('test.q1_correct_opt')::uuid]
    );

    -- Second call resumes the exact same attempt with saved answer and option order.
    v_start2 := public.start_attempt('33333333-3333-3333-3333-333333333311'::uuid);

    reset role;
    perform set_config('test.s1_attempt_id', v_start1 -> 'attempt' ->> 'id', true);
    perform set_config('test.s1_attempt_id2', v_start2 -> 'attempt' ->> 'id', true);
    perform set_config('test.s1_ranked', v_start1 -> 'attempt' ->> 'counts_for_leaderboard', true);
    perform set_config('test.s1_replay', v_start1 -> 'attempt' ->> 'is_replay', true);
    perform set_config('test.s1_resumed_sel', (v_start2 -> 'questions' -> 0 -> 'selected_option_ids' ->> 0), true);
    perform set_config('test.s1_opts1', (v_start1 -> 'questions' -> 0 -> 'options')::text, true);
    perform set_config('test.s1_opts2', (v_start2 -> 'questions' -> 0 -> 'options')::text, true);
    perform set_config('test.s1_has_key_leak', ((v_start1 -> 'questions' -> 0) ? 'correct_option_ids')::text, true);
end $$;

select is(current_setting('test.s1_ranked'), 'true', 'Joining within grace_minutes sets counts_for_leaderboard=true');
select is(current_setting('test.s1_replay'), 'false', 'Joining inside live window sets is_replay=false');
select is(current_setting('test.s1_attempt_id2'), current_setting('test.s1_attempt_id'), 'Second start_attempt call resumes the same in_progress attempt');
select is(current_setting('test.s1_resumed_sel'), current_setting('test.q1_correct_opt'), 'Resumed attempt includes saved answer');
select is(current_setting('test.s1_opts1'), current_setting('test.s1_opts2'), 'Resumed attempt preserves exact option_order');
select is(current_setting('test.s1_has_key_leak'), 'false', 'start_attempt response does not expose correct_option_ids');

-- 7. check_answer fails on live quiz q1 before ends_at, and works on open quiz q2.
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111301","role":"authenticated"}',
    true
);
select throws_ok(
    format(
        $$select public.check_answer(%L::uuid, %L::uuid, %L::uuid)$$,
        current_setting('test.s1_attempt_id'),
        current_setting('test.q1_id'),
        current_setting('test.q1_correct_opt')
    ),
    '42501',
    null,
    'check_answer fails for student on a live quiz before ends_at'
);

-- Faculty cannot call check_answer on another user's live attempt before ends_at.
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111304","role":"authenticated"}',
    true
);
select throws_ok(
    format(
        $$select public.check_answer(%L::uuid, %L::uuid, %L::uuid)$$,
        current_setting('test.s1_attempt_id'),
        current_setting('test.q1_id'),
        current_setting('test.q1_correct_opt')
    ),
    '42501',
    null,
    'check_answer fails for faculty on another user live attempt before ends_at'
);

set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111301","role":"authenticated"}',
    true
);

do $$
declare
    v_open_start jsonb;
begin
    v_open_start := public.start_attempt('33333333-3333-3333-3333-333333333312'::uuid);
    perform set_config('test.s1_open_attempt_id', v_open_start -> 'attempt' ->> 'id', true);
end $$;

select is(
    (public.check_answer(
        current_setting('test.s1_open_attempt_id')::uuid,
        current_setting('test.q2_id')::uuid,
        current_setting('test.q2_correct_opt')::uuid
    ) ->> 'is_correct'),
    'true',
    'check_answer works immediately for a published open quiz attempt'
);

-- 9. Student1 submits within 30s grace (60s total_time_sec + 15s elapsed = 75s <= 90s), gets score 1/1, and cannot start a 2nd ranked attempt inside window.
reset role;
update public.quiz_attempts
set started_at = now() - interval '75 seconds'
where id = current_setting('test.s1_attempt_id')::uuid;

set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111301","role":"authenticated"}',
    true
);
select is(
    (public.submit_attempt(current_setting('test.s1_attempt_id')::uuid) ->> 'score')::integer,
    1,
    'submit_attempt succeeds within 30s grace and grades score=1 on server'
);

select throws_ok(
    $$select public.start_attempt('33333333-3333-3333-3333-333333333311'::uuid)$$,
    '23505',
    null,
    'Live quiz allows only one normal attempt inside [starts_at, ends_at]'
);

-- 11. Student2 starts after total time + 30s passes -> submit_attempt rejects!
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111302","role":"authenticated"}',
    true
);
do $$
declare
    v_res jsonb;
begin
    v_res := public.start_attempt('33333333-3333-3333-3333-333333333311'::uuid);
    perform set_config('test.s2_attempt_id', v_res -> 'attempt' ->> 'id', true);
end $$;

reset role;
update public.quiz_attempts
set started_at = now() - interval '95 seconds'
where id = current_setting('test.s2_attempt_id')::uuid;

set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111302","role":"authenticated"}',
    true
);
select throws_ok(
    format($$select public.submit_attempt(%L::uuid)$$, current_setting('test.s2_attempt_id')),
    '22023',
    null,
    'submit_attempt rejects after total_time_sec + 30 seconds'
);

-- 12. log_violation auto-submits Student3 at max_violations = 2.
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111303","role":"authenticated"}',
    true
);
do $$
declare
    v_res jsonb;
begin
    v_res := public.start_attempt('33333333-3333-3333-3333-333333333311'::uuid);
    perform set_config('test.s3_attempt_id', v_res -> 'attempt' ->> 'id', true);
end $$;

select is(
    (public.log_violation(current_setting('test.s3_attempt_id')::uuid) ->> 'auto_submitted'),
    'false',
    'First violation does not auto-submit when max_violations = 2'
);
select is(
    (public.log_violation(current_setting('test.s3_attempt_id')::uuid) ->> 'status'),
    'auto_submitted',
    'Second violation auto-submits attempt at max_violations = 2'
);

-- 14. Joining after grace_minutes (but before ends_at) produces an unranked attempt.
reset role;
update public.quizzes
set starts_at = now() - interval '10 minutes',
    ends_at = now() + interval '10 minutes',
    grace_minutes = 5
where id = '33333333-3333-3333-3333-333333333311';

-- Delete s2's expired attempt for clean late-join test or use a fresh quiz? Let's use a fresh live quiz C for late join + ended replay!
insert into public.quizzes (
    id, title, subject_id, kind, total_time_sec,
    starts_at, ends_at, grace_minutes, status, created_by
)
values (
    '33333333-3333-3333-3333-333333333313',
    'Late Join Quiz',
    '22222222-2222-2222-2222-222222222301',
    'live',
    300,
    now() - interval '10 minutes',
    now() + interval '10 minutes',
    5,
    'published',
    '11111111-1111-1111-1111-111111111304'
);
insert into public.quiz_quiz_questions (quiz_id, question_id, position)
values ('33333333-3333-3333-3333-333333333313', current_setting('test.q1_id')::uuid, 0);

set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111302","role":"authenticated"}',
    true
);
do $$
declare
    v_late jsonb;
begin
    v_late := public.start_attempt('33333333-3333-3333-3333-333333333313'::uuid);
    perform set_config('test.late_ranked', v_late -> 'attempt' ->> 'counts_for_leaderboard', true);
    perform set_config('test.late_replay', v_late -> 'attempt' ->> 'is_replay', true);
end $$;

select is(current_setting('test.late_ranked'), 'false', 'Joining after grace_minutes sets counts_for_leaderboard=false');
select is(current_setting('test.late_replay'), 'false', 'Joining after grace_minutes but before ends_at is still is_replay=false');

-- 16. After ends_at, start_attempt creates a replay, and check_answer now works for q1!
reset role;
update public.quizzes
set starts_at = now() - interval '30 minutes',
    ends_at = now() - interval '1 minute'
where id in ('33333333-3333-3333-3333-333333333311', '33333333-3333-3333-3333-333333333313');

set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111301","role":"authenticated"}',
    true
);
do $$
declare
    v_rep jsonb;
begin
    v_rep := public.start_attempt('33333333-3333-3333-3333-333333333311'::uuid);
    perform set_config('test.s1_replay_attempt_id', v_rep -> 'attempt' ->> 'id', true);
    perform set_config('test.rep_flag', v_rep -> 'attempt' ->> 'is_replay', true);
    perform set_config('test.rep_ranked', v_rep -> 'attempt' ->> 'counts_for_leaderboard', true);
    perform set_config('test.rep_time', coalesce(v_rep -> 'attempt' ->> 'total_time_sec', 'null'), true);
end $$;

select is(current_setting('test.rep_flag'), 'true', 'start_attempt after ends_at creates a replay (is_replay=true)');
select is(current_setting('test.rep_ranked'), 'false', 'Replay attempt has counts_for_leaderboard=false');
select is(current_setting('test.rep_time'), 'null', 'Replay attempt has no timer (total_time_sec=null)');

select is(
    (public.check_answer(
        current_setting('test.s1_replay_attempt_id')::uuid,
        current_setting('test.q1_id')::uuid,
        current_setting('test.q1_correct_opt')::uuid
    ) ->> 'is_correct'),
    'true',
    'check_answer works on a live quiz replay after ends_at'
);

-- Student2's expired in_progress attempt on Quiz A gets auto-finalized cleanly when Student2 starts a replay after ends_at.
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111302","role":"authenticated"}',
    true
);
select is(
    (public.start_attempt('33333333-3333-3333-3333-333333333311'::uuid) -> 'attempt' ->> 'is_replay'),
    'true',
    'Expired in_progress live attempt is auto-finalized so replay can start after ends_at'
);

reset role;
select is(
    (select status::text from public.quiz_attempts where id = current_setting('test.s2_attempt_id')::uuid),
    'auto_submitted',
    'Previously expired in_progress attempt was finalized as auto_submitted'
);

select * from finish();
rollback;
