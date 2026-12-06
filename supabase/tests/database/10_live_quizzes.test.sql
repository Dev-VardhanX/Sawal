-- Test 10: S8a live quizzes — create/update/status/delete locks, get_server_time,
--          start_attempt hard-stop deadline & payload, forward-only show_question,
--          current-question + tolerance save_answer, violation auto-submit & idempotency,
--          submit_attempt grace & forfeit, ends_at + 30s unlock, and top-50 + own leaderboard.
begin;
set local search_path = public, extensions;

select plan(53);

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

-- Seed faculty, admin, and core students
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111112001', 's10_fac@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111112002', 's10_admin@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111112003', 's10_stu1@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111112004', 's10_stu2@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111112005', 's10_stu3@college.edu');

update public.profiles
set role = 'faculty', status = 'active', name = 'Prof Ten', department = 'CSE'
where id = '11111111-1111-1111-1111-111111112001';

update public.profiles
set role = 'admin', status = 'active', name = 'Admin Ten'
where id = '11111111-1111-1111-1111-111111112002';

update public.profiles
set role = 'student', status = 'active', name = 'Alice Ten', branch = 'CSE', year = 2, section = 'A', college_roll = 'S10-001'
where id = '11111111-1111-1111-1111-111111112003';

update public.profiles
set role = 'student', status = 'active', name = 'Bob Ten', branch = 'CSE', year = 2, section = 'A', college_roll = 'S10-002'
where id = '11111111-1111-1111-1111-111111112004';

update public.profiles
set role = 'student', status = 'active', name = 'Carol Ten', branch = 'CSE', year = 2, section = 'A', college_roll = 'S10-003'
where id = '11111111-1111-1111-1111-111111112005';

insert into public.subjects (id, branch, year, semester, name, created_by)
values ('22222222-2222-2222-2222-222222222001', 'CSE', 2, 3, 'Operating Systems S10', '11111111-1111-1111-1111-111111112001');

do $$
declare
    v_q1 jsonb;
    v_q2 jsonb;
    v_q3 jsonb;
begin
    perform set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111112001","role":"authenticated"}', true);
    set local role authenticated;

    v_q1 := public.create_question(
        '22222222-2222-2222-2222-222222222001'::uuid,
        null,
        'Q1 Process state after fork?',
        '[{"body":"Ready"},{"body":"Terminated"}]'::jsonb,
        array[0],
        'Child starts ready',
        null,
        'single'::public.question_type,
        20,
        true
    );
    v_q2 := public.create_question(
        '22222222-2222-2222-2222-222222222001'::uuid,
        null,
        'Q2 Mutex ensures mutual exclusion?',
        '[{"body":"True"},{"body":"False"}]'::jsonb,
        array[0],
        'Mutex locks critical section',
        null,
        'single'::public.question_type,
        null,
        true
    );
    v_q3 := public.create_question(
        '22222222-2222-2222-2222-222222222001'::uuid,
        null,
        'Q3 Virtual memory uses paging?',
        '[{"body":"Yes"},{"body":"No"}]'::jsonb,
        array[0],
        'Paging maps virtual to physical frames',
        null,
        'single'::public.question_type,
        30,
        true
    );

    reset role;
    perform set_config('test.s10_q1', v_q1 ->> 'id', true);
    perform set_config('test.s10_q1_c', v_q1 -> 'correct_option_ids' ->> 0, true);
    perform set_config('test.s10_q2', v_q2 ->> 'id', true);
    perform set_config('test.s10_q2_c', v_q2 -> 'correct_option_ids' ->> 0, true);
    perform set_config('test.s10_q3', v_q3 ->> 'id', true);
    perform set_config('test.s10_q3_c', v_q3 -> 'correct_option_ids' ->> 0, true);
end $$;

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111112001","role":"authenticated"}', true);

-- 1-7. Live validation checks on create_quiz
select throws_ok(
    format(
        $$select public.create_quiz('Past Start', '22222222-2222-2222-2222-222222222001'::uuid, null, false, false, null, array[%L::uuid], 'live'::public.quiz_kind, now() - interval '5 minutes', now() + interval '10 minutes', 120)$$,
        current_setting('test.s10_q1')
    ),
    '22023',
    null,
    'create_quiz rejects live quiz with starts_at in the past'
);

select throws_ok(
    format(
        $$select public.create_quiz('End Before Start', '22222222-2222-2222-2222-222222222001'::uuid, null, false, false, null, array[%L::uuid], 'live'::public.quiz_kind, now() + interval '10 minutes', now() + interval '5 minutes', 120)$$,
        current_setting('test.s10_q1')
    ),
    '22023',
    null,
    'create_quiz rejects live quiz when ends_at <= starts_at'
);

select throws_ok(
    format(
        $$select public.create_quiz('No Timing Rule', '22222222-2222-2222-2222-222222222001'::uuid, null, false, false, null, array[%L::uuid, %L::uuid], 'live'::public.quiz_kind, now() + interval '5 minutes', now() + interval '15 minutes', null, null)$$,
        current_setting('test.s10_q1'),
        current_setting('test.s10_q2')
    ),
    '22023',
    null,
    'create_quiz rejects live quiz with no total_time_sec and untimed question without default'
);

select throws_ok(
    format(
        $$select public.create_quiz('Too Long Total', '22222222-2222-2222-2222-222222222001'::uuid, null, false, false, null, array[%L::uuid], 'live'::public.quiz_kind, now() + interval '5 minutes', now() + interval '7 minutes', 300)$$,
        current_setting('test.s10_q1')
    ),
    '22023',
    null,
    'create_quiz rejects live quiz when total_time_sec exceeds window length'
);

select throws_ok(
    format(
        $$select public.create_quiz('Open With Live', '22222222-2222-2222-2222-222222222001'::uuid, null, false, false, null, array[%L::uuid], 'open'::public.quiz_kind, now() + interval '5 minutes', now() + interval '15 minutes', 120)$$,
        current_setting('test.s10_q1')
    ),
    '22023',
    null,
    'create_quiz rejects open quiz that specifies live scheduling/timer fields'
);

select throws_ok(
    format(
        $$select public.create_quiz('Bad Violations', '22222222-2222-2222-2222-222222222001'::uuid, null, false, false, null, array[%L::uuid], 'live'::public.quiz_kind, now() + interval '5 minutes', now() + interval '15 minutes', 120, null, 11, 5, 'names'::public.leaderboard_visibility)$$,
        current_setting('test.s10_q1')
    ),
    '22023',
    null,
    'create_quiz rejects max_violations > 10'
);

select throws_ok(
    format(
        $$select public.create_quiz('Bad Grace', '22222222-2222-2222-2222-222222222001'::uuid, null, false, false, null, array[%L::uuid], 'live'::public.quiz_kind, now() + interval '5 minutes', now() + interval '15 minutes', 120, null, 3, 31, 'names'::public.leaderboard_visibility)$$,
        current_setting('test.s10_q1')
    ),
    '22023',
    null,
    'create_quiz rejects grace_minutes > 30'
);

-- 8. Per-question-only live quiz is accepted (total_time_sec null, default_time_per_question_sec = 20)
do $$
declare
    v_pq jsonb;
begin
    perform set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111112001","role":"authenticated"}', true);
    set local role authenticated;

    v_pq := public.create_quiz(
        'Per-Question Live Draft',
        '22222222-2222-2222-2222-222222222001'::uuid,
        null,
        false,
        false,
        null,
        array[current_setting('test.s10_q1')::uuid, current_setting('test.s10_q2')::uuid],
        'live'::public.quiz_kind,
        now() + interval '10 minutes',
        now() + interval '30 minutes',
        null,
        20,
        3,
        5,
        'names'::public.leaderboard_visibility
    );
    perform set_config('test.s10_pq_quiz', v_pq ->> 'id', true);
end $$;

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111112001","role":"authenticated"}', true);

select is(
    (select total_time_sec is null and default_time_per_question_sec = 20 from public.quizzes where id = current_setting('test.s10_pq_quiz')::uuid),
    true,
    'create_quiz accepts per-question-only live quiz without total_time_sec'
);

-- 9-10. Schedule and question set editable before starts_at & zero attempts; past reschedule rejected
select is(
    (public.update_quiz(
        current_setting('test.s10_pq_quiz')::uuid,
        'OS Live Updated',
        '22222222-2222-2222-2222-222222222001'::uuid,
        null,
        false,
        false,
        null,
        array[current_setting('test.s10_q1')::uuid, current_setting('test.s10_q2')::uuid, current_setting('test.s10_q3')::uuid],
        'live'::public.quiz_kind,
        now() + interval '20 minutes',
        now() + interval '40 minutes',
        120,
        15,
        2,
        5,
        'names'::public.leaderboard_visibility
    ) ->> 'question_count')::integer,
    3,
    'update_quiz allows updating schedule and question set before starts_at with zero attempts'
);

select throws_ok(
    format(
        $$select public.update_quiz(%L::uuid, 'OS Live Updated', '22222222-2222-2222-2222-222222222001'::uuid, null, false, false, null, array[%L::uuid, %L::uuid, %L::uuid], 'live'::public.quiz_kind, now() - interval '1 minute', now() + interval '40 minutes', 120, 15, 2, 5, 'names'::public.leaderboard_visibility)$$,
        current_setting('test.s10_pq_quiz'),
        current_setting('test.s10_q1'),
        current_setting('test.s10_q2'),
        current_setting('test.s10_q3')
    ),
    '22023',
    null,
    'update_quiz rejects rescheduling starts_at into the past'
);

-- 11-15. Backdate starts_at to past (still draft) -> cannot publish, cannot change schedule/questions, CAN change title/visibility, CAN delete draft (or publish first then test locks)
-- First test deleting an untouched draft, then recreate & publish before starts_at for live run
select is(
    (public.delete_quiz(current_setting('test.s10_pq_quiz')::uuid) ->> 'deleted'),
    'true',
    'delete_quiz deletes an unattempted draft live quiz'
);

do $$
declare
    v_live jsonb;
    v_past_draft jsonb;
begin
    perform set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111112001","role":"authenticated"}', true);
    set local role authenticated;

    v_past_draft := public.create_quiz(
        'Expired Draft Live',
        '22222222-2222-2222-2222-222222222001'::uuid,
        null,
        false,
        false,
        null,
        array[current_setting('test.s10_q1')::uuid],
        'live'::public.quiz_kind,
        now() + interval '10 minutes',
        now() + interval '30 minutes',
        120,
        null,
        3,
        5,
        'names'::public.leaderboard_visibility
    );

    v_live := public.create_quiz(
        'OS Live Main',
        '22222222-2222-2222-2222-222222222001'::uuid,
        null,
        false,
        false,
        null,
        array[current_setting('test.s10_q1')::uuid, current_setting('test.s10_q2')::uuid, current_setting('test.s10_q3')::uuid],
        'live'::public.quiz_kind,
        now() + interval '5 minutes',
        now() + interval '25 minutes',
        120,
        15,
        2,
        5,
        'names'::public.leaderboard_visibility
    );
    perform public.set_quiz_status((v_live ->> 'id')::uuid, 'published'::public.quiz_status);

    reset role;
    update public.quizzes
    set starts_at = now() - interval '1 minute',
        ends_at = now() + interval '20 minutes'
    where id = (v_past_draft ->> 'id')::uuid;

    perform set_config('test.s10_past_draft', v_past_draft ->> 'id', true);
    perform set_config('test.s10_live_quiz', v_live ->> 'id', true);
end $$;

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111112001","role":"authenticated"}', true);

select throws_ok(
    format($$select public.set_quiz_status(%L::uuid, 'published'::public.quiz_status)$$, current_setting('test.s10_past_draft')),
    '22023',
    null,
    'set_quiz_status rejects publishing a draft live quiz whose starts_at already passed'
);

-- 16. get_server_time returns server clock close to now()
select ok(
    abs(extract(epoch from (public.get_server_time() - now()))) < 5,
    'get_server_time() returns authoritative server clock'
);

-- 17. Student cannot start live quiz before starts_at
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111112003","role":"authenticated"}', true);
select throws_ok(
    format($$select public.start_attempt(%L::uuid)$$, current_setting('test.s10_live_quiz')),
    '22023',
    null,
    'start_attempt rejects live quiz before starts_at'
);

-- Open live window (started 1 min ago, inside 5 min grace, ends in 20 min)
reset role;
update public.quizzes
set starts_at = now() - interval '1 minute',
    ends_at = now() + interval '20 minutes'
where id = current_setting('test.s10_live_quiz')::uuid;

-- 18-19. Faculty cannot delete published quiz; after starts_at update_quiz locks schedule/questions but allows title & visibility
set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111112001","role":"authenticated"}', true);

select throws_ok(
    format($$select public.delete_quiz(%L::uuid)$$, current_setting('test.s10_live_quiz')),
    '22023',
    null,
    'delete_quiz rejects published live quiz'
);

select throws_ok(
    format(
        $$select public.update_quiz(%L::uuid, 'OS Live Main', '22222222-2222-2222-2222-222222222001'::uuid, null, false, false, null, array[%L::uuid], 'live'::public.quiz_kind, (select starts_at from public.quizzes where id = %L::uuid), (select ends_at from public.quizzes where id = %L::uuid), 120, 15, 2, 5, 'names'::public.leaderboard_visibility)$$,
        current_setting('test.s10_live_quiz'),
        current_setting('test.s10_q1'),
        current_setting('test.s10_live_quiz'),
        current_setting('test.s10_live_quiz')
    ),
    '22023',
    null,
    'update_quiz rejects question-set change once starts_at has passed'
);

select throws_ok(
    format(
        $$select public.update_quiz(%L::uuid, 'OS Live Main', '22222222-2222-2222-2222-222222222001'::uuid, null, false, false, null, array[%L::uuid, %L::uuid, %L::uuid], 'live'::public.quiz_kind, now() + interval '10 minutes', now() + interval '30 minutes', 120, 15, 2, 5, 'names'::public.leaderboard_visibility)$$,
        current_setting('test.s10_live_quiz'),
        current_setting('test.s10_q1'),
        current_setting('test.s10_q2'),
        current_setting('test.s10_q3')
    ),
    '22023',
    null,
    'update_quiz rejects schedule change once starts_at has passed'
);

select is(
    (
        select (r ->> 'title') || '|' || (r ->> 'leaderboard_visibility')
        from (
            select public.update_quiz(
                current_setting('test.s10_live_quiz')::uuid,
                'OS Live Renamed',
                '22222222-2222-2222-2222-222222222001'::uuid,
                null,
                false,
                false,
                null,
                array[current_setting('test.s10_q1')::uuid, current_setting('test.s10_q2')::uuid, current_setting('test.s10_q3')::uuid],
                'live'::public.quiz_kind,
                (select starts_at from public.quizzes where id = current_setting('test.s10_live_quiz')::uuid),
                (select ends_at from public.quizzes where id = current_setting('test.s10_live_quiz')::uuid),
                120,
                15,
                2,
                5,
                'initials'::public.leaderboard_visibility
            ) as r
        ) t
    ),
    'OS Live Renamed|initials',
    'update_quiz allows updating title and leaderboard_visibility after starts_at'
);

-- Reset visibility back to names for leaderboard test clarity later
reset role;
update public.quizzes set leaderboard_visibility = 'names' where id = current_setting('test.s10_live_quiz')::uuid;

-- 20. Student1 starts attempt inside grace -> inspect payload keys, no secrets, deadline, current_position, per-question limits
set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111112003","role":"authenticated"}', true);

do $$
declare
    v_start jsonb;
begin
    v_start := public.start_attempt(current_setting('test.s10_live_quiz')::uuid);
    perform set_config('test.s10_a1', v_start -> 'attempt' ->> 'id', true);
    perform set_config('test.s10_a1_ranked', v_start -> 'attempt' ->> 'counts_for_leaderboard', true);
    perform set_config('test.s10_a1_pos', v_start -> 'attempt' ->> 'current_position', true);
    perform set_config('test.s10_a1_has_sn', ((v_start -> 'attempt') ? 'server_now')::text, true);
    perform set_config('test.s10_a1_has_dl', ((v_start -> 'attempt') ? 'deadline')::text, true);
    perform set_config('test.s10_a1_dl_diff', (
        abs(extract(epoch from (
            (v_start -> 'attempt' ->> 'deadline')::timestamptz
            - ((v_start -> 'attempt' ->> 'started_at')::timestamptz + interval '120 seconds')
        ))) < 1
    )::text, true);
    -- Verify Q1 uses override (20s), Q2 uses default (15s), Q3 uses override (30s)
    perform set_config(
        'test.s10_a1_limits',
        (v_start -> 'questions' -> 0 ->> 'time_limit_sec') || ',' ||
        (v_start -> 'questions' -> 1 ->> 'time_limit_sec') || ',' ||
        (v_start -> 'questions' -> 2 ->> 'time_limit_sec'),
        true
    );
    perform set_config(
        'test.s10_a1_leaks',
        (
            ((v_start -> 'questions' -> 0) ? 'correct_option_ids')
            or ((v_start -> 'questions' -> 0) ? 'explanation')
        )::text,
        true
    );
end $$;

select is(current_setting('test.s10_a1_ranked'), 'true', 'Student joining inside grace_minutes is ranked');
select is(current_setting('test.s10_a1_pos'), '0', 'New attempt starts at current_position = 0');
select is(current_setting('test.s10_a1_has_sn') || '|' || current_setting('test.s10_a1_has_dl') || '|' || current_setting('test.s10_a1_dl_diff'), 'true|true|true', 'start_attempt returns server_now and hard-stop deadline');
select is(current_setting('test.s10_a1_limits'), '20,15,30', 'start_attempt includes per-question overrides and default_time_per_question_sec');
select is(current_setting('test.s10_a1_leaks'), 'false', 'start_attempt payload has no correct_option_ids or explanation');

-- 21-26. Forward-only show_question & current-question + tolerance save_answer
-- Cannot save Q2 (position 1) before advancing to position 1
select throws_ok(
    format(
        $$select public.save_answer(%L::uuid, %L::uuid, array[%L::uuid])$$,
        current_setting('test.s10_a1'),
        current_setting('test.s10_q2'),
        current_setting('test.s10_q2_c')
    ),
    '22023',
    null,
    'save_answer rejects future non-current question'
);

-- Cannot jump +2 to position 2 from position 0
select throws_ok(
    format($$select public.show_question(%L::uuid, 2)$$, current_setting('test.s10_a1')),
    '22023',
    null,
    'show_question rejects skipping ahead +2 positions'
);

-- Re-showing current position 0 keeps original shown_at; advancing to 1 (skipping Q0!) succeeds
select is(
    (public.show_question(current_setting('test.s10_a1')::uuid, 1) ->> 'position')::integer,
    1,
    'show_question allows advancing to current_position + 1 (skipping allowed)'
);

-- Backward show_question(0) from position 1 rejected
select throws_ok(
    format($$select public.show_question(%L::uuid, 0)$$, current_setting('test.s10_a1')),
    '22023',
    null,
    'show_question rejects going backward to position 0'
);

-- Saving answer to past Q0 while at current_position = 1 rejected
select throws_ok(
    format(
        $$select public.save_answer(%L::uuid, %L::uuid, array[%L::uuid])$$,
        current_setting('test.s10_a1'),
        current_setting('test.s10_q1'),
        current_setting('test.s10_q1_c')
    ),
    '22023',
    null,
    'save_answer rejects past non-current question in live quiz'
);

-- Q1 (at pos 1) has limit 15s: backdate shown_at by 16.5s -> inside +2s tolerance -> accepted!
reset role;
update public.quiz_attempt_questions
set shown_at = now() - interval '16.5 seconds'
where attempt_id = current_setting('test.s10_a1')::uuid
  and position = 1;

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111112003","role":"authenticated"}', true);

select is(
    (public.save_answer(
        current_setting('test.s10_a1')::uuid,
        current_setting('test.s10_q2')::uuid,
        array[current_setting('test.s10_q2_c')::uuid]
    ) ->> 'saved'),
    'true',
    'save_answer allows saving within per-question time limit + 2s network tolerance'
);

-- Resuming preserves current_position = 1 and saved answer for Q2
select is(
    (
        select (r -> 'attempt' ->> 'current_position') || '|' || (r -> 'questions' -> 1 -> 'selected_option_ids' ->> 0)
        from (select public.start_attempt(current_setting('test.s10_live_quiz')::uuid) as r) t
    ),
    '1|' || current_setting('test.s10_q2_c'),
    'Resume payload preserves current_position and saved answers'
);

-- Advance to Q3 (pos 2, limit 30s), backdate shown_at by 33s (> 30s + 2s tolerance) -> rejected!
select is(
    (public.show_question(current_setting('test.s10_a1')::uuid, 2) ->> 'time_limit_sec')::integer,
    30,
    'show_question returns question time_limit_sec on advance to position 2'
);

reset role;
update public.quiz_attempt_questions
set shown_at = now() - interval '33 seconds'
where attempt_id = current_setting('test.s10_a1')::uuid
  and position = 2;

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111112003","role":"authenticated"}', true);

select throws_ok(
    format(
        $$select public.save_answer(%L::uuid, %L::uuid, array[%L::uuid])$$,
        current_setting('test.s10_a1'),
        current_setting('test.s10_q3'),
        current_setting('test.s10_q3_c')
    ),
    '22023',
    null,
    'save_answer rejects after per-question time limit + 2s tolerance'
);

-- Student1 checks answer while in_progress (denied) & submits early (score = 1), review still denied before ends_at + 30s
select throws_ok(
    format($$select public.check_answer(%L::uuid, %L::uuid, %L::uuid)$$, current_setting('test.s10_a1'), current_setting('test.s10_q2'), current_setting('test.s10_q2_c')),
    '42501',
    null,
    'check_answer denied for student still playing live quiz'
);

select is(
    (public.submit_attempt(current_setting('test.s10_a1')::uuid) ->> 'score')::integer,
    1,
    'submit_attempt grades early live submission on server'
);

-- Duplicate live attempt inside window rejected after first attempt is submitted
select throws_ok(
    format($$select public.start_attempt(%L::uuid)$$, current_setting('test.s10_live_quiz')),
    '23505',
    null,
    'Live quiz rejects second non-replay attempt inside window'
);

select throws_ok(
    format($$select public.get_attempt_review(%L::uuid)$$, current_setting('test.s10_a1')),
    '42501',
    null,
    'get_attempt_review denied before ends_at + 30s even after early submit'
);

-- Faculty taking the same live quiz as a student is ALSO denied review before ends_at + 30s
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111112001","role":"authenticated"}', true);
do $$
declare
    v_fac_att jsonb;
begin
    v_fac_att := public.start_attempt(current_setting('test.s10_live_quiz')::uuid);
    perform set_config('test.s10_fac_att', v_fac_att -> 'attempt' ->> 'id', true);
    perform public.submit_attempt((v_fac_att -> 'attempt' ->> 'id')::uuid, false);
end $$;

select throws_ok(
    format($$select public.get_attempt_review(%L::uuid)$$, current_setting('test.s10_fac_att')),
    '42501',
    null,
    'get_attempt_review denied before ends_at + 30s even for faculty calling as student'
);

-- 27. Late-join student2: after grace -> unranked, and deadline capped at ends_at when total_time_sec (120s) > remaining window (40s)
reset role;
update public.quizzes
set starts_at = now() - interval '10 minutes',
    ends_at = now() + interval '40 seconds'
where id = current_setting('test.s10_live_quiz')::uuid;

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111112004","role":"authenticated"}', true);

do $$
declare
    v_late jsonb;
begin
    v_late := public.start_attempt(current_setting('test.s10_live_quiz')::uuid);
    perform set_config('test.s10_a2', v_late -> 'attempt' ->> 'id', true);
    perform set_config('test.s10_a2_ranked', v_late -> 'attempt' ->> 'counts_for_leaderboard', true);
    perform set_config('test.s10_a2_dl_capped', (
        abs(extract(epoch from (
            (v_late -> 'attempt' ->> 'deadline')::timestamptz
            - (select ends_at from public.quizzes where id = current_setting('test.s10_live_quiz')::uuid)
        ))) < 1
    )::text, true);
end $$;

select is(current_setting('test.s10_a2_ranked'), 'false', 'Late join after grace is unranked');
select is(current_setting('test.s10_a2_dl_capped'), 'true', 'Late-join deadline is hard-capped at ends_at');

-- Forfeit test on Student2
select is(
    (public.submit_attempt(current_setting('test.s10_a2')::uuid, true) ->> 'status'),
    'forfeited',
    'submit_attempt(forfeit => true) stores status = forfeited'
);

-- 28. Violation auto-submit + last_violation_at + idempotency on Student3, and late submit (> deadline + 30s) on a second quiz
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111112005","role":"authenticated"}', true);
do $$
declare
    v_s3 jsonb;
    v_v1 jsonb;
    v_v2 jsonb;
    v_v3 jsonb;
begin
    v_s3 := public.start_attempt(current_setting('test.s10_live_quiz')::uuid);
    perform set_config('test.s10_a3', v_s3 -> 'attempt' ->> 'id', true);

    v_v1 := public.log_violation((v_s3 -> 'attempt' ->> 'id')::uuid);
    v_v2 := public.log_violation((v_s3 -> 'attempt' ->> 'id')::uuid);
    -- Idempotent call after auto_submit
    v_v3 := public.log_violation((v_s3 -> 'attempt' ->> 'id')::uuid);

    perform set_config('test.s10_v_check',
        (v_v1 ->> 'violations') || '|' ||
        (((v_v1 ->> 'last_violation_at') is not null)::text) || '|' ||
        (v_v2 ->> 'status') || '|' ||
        (v_v2 ->> 'auto_submitted') || '|' ||
        (v_v3 ->> 'violations') || '|' ||
        (v_v3 ->> 'status'),
        true
    );
end $$;

select is(
    current_setting('test.s10_v_check'),
    '1|true|auto_submitted|true|2|auto_submitted',
    'log_violation records last_violation_at, auto-submits at max_violations, and is idempotent after finalize'
);

-- 29-31. Review & check_answer unlock check around ends_at + 30s
-- Move ends_at to 15 seconds ago (so inside the 30s grace window: ends_at < now() < ends_at + 30s!)
reset role;
update public.quizzes
set starts_at = now() - interval '20 minutes',
    ends_at = now() - interval '15 seconds'
where id = current_setting('test.s10_live_quiz')::uuid;

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111112003","role":"authenticated"}', true);

select throws_ok(
    format($$select public.get_attempt_review(%L::uuid)$$, current_setting('test.s10_a1')),
    '42501',
    null,
    'get_attempt_review stays locked during the 30s grace after ends_at'
);

-- Even a replay started during ends_at..ends_at+30s cannot call check_answer yet
do $$
declare
    v_rep_early jsonb;
begin
    v_rep_early := public.start_attempt(current_setting('test.s10_live_quiz')::uuid);
    perform set_config('test.s10_rep', v_rep_early -> 'attempt' ->> 'id', true);
end $$;

select throws_ok(
    format($$select public.check_answer(%L::uuid, %L::uuid, %L::uuid)$$, current_setting('test.s10_rep'), current_setting('test.s10_q1'), current_setting('test.s10_q1_c')),
    '42501',
    null,
    'check_answer on live replay stays locked during ends_at + 30s grace window'
);

-- Now pass ends_at + 30s (ends_at = 40s ago) -> BOTH review and replay check_answer unlock!
reset role;
update public.quizzes
set ends_at = now() - interval '40 seconds'
where id = current_setting('test.s10_live_quiz')::uuid;

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111112003","role":"authenticated"}', true);

select is(
    (public.get_attempt_review(current_setting('test.s10_a1')::uuid) -> 'attempt' ->> 'score')::integer,
    1,
    'get_attempt_review unlocks after ends_at + 30 seconds'
);

select is(
    (public.check_answer(current_setting('test.s10_rep')::uuid, current_setting('test.s10_q1')::uuid, current_setting('test.s10_q1_c')::uuid) ->> 'is_correct'),
    'true',
    'check_answer on replay after ends_at + 30 seconds behaves like an open quiz'
);

-- Archiving an attempted live quiz is allowed any time via set_quiz_status
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111112001","role":"authenticated"}', true);
select is(
    (public.set_quiz_status(current_setting('test.s10_live_quiz')::uuid, 'archived'::public.quiz_status) ->> 'status'),
    'archived',
    'set_quiz_status allows archiving an attempted live quiz any time'
);

-- 32. Submit rejected after deadline + 30s
reset role;
insert into public.quizzes (
    id, title, subject_id, kind, total_time_sec,
    starts_at, ends_at, grace_minutes, status, created_by
)
values (
    '33333333-3333-3333-3333-333333332099',
    'Late Submit Test',
    '22222222-2222-2222-2222-222222222001',
    'live',
    60,
    now() - interval '2 minutes',
    now() + interval '10 minutes',
    5,
    'published',
    '11111111-1111-1111-1111-111111112001'
);
insert into public.quiz_quiz_questions (quiz_id, question_id, position)
values ('33333333-3333-3333-3333-333333332099', current_setting('test.s10_q1')::uuid, 0);

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111112003","role":"authenticated"}', true);
do $$
declare
    v_ls jsonb;
begin
    v_ls := public.start_attempt('33333333-3333-3333-3333-333333332099'::uuid);
    perform set_config('test.s10_late_sub', v_ls -> 'attempt' ->> 'id', true);
end $$;

reset role;
update public.quiz_attempts
set started_at = now() - interval '95 seconds'
where id = current_setting('test.s10_late_sub')::uuid;

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111112003","role":"authenticated"}', true);
select throws_ok(
    format($$select public.submit_attempt(%L::uuid)$$, current_setting('test.s10_late_sub')),
    '22023',
    null,
    'submit_attempt rejects after deadline + 30 seconds'
);

-- 33-36. Leaderboard: 55 ranked users + 1 replay + 1 forfeit + 1 unranked + 1 auto_submitted
--        Caller at rank 54 gets 51 rows (top 50 + own row with rank 54); hidden returns 0 rows.
reset role;
insert into public.quizzes (
    id, title, subject_id, kind, total_time_sec,
    starts_at, ends_at, grace_minutes, leaderboard_visibility, status, created_by
)
values (
    '33333333-3333-3333-3333-333333332055',
    'Scale Leaderboard Quiz',
    '22222222-2222-2222-2222-222222222001',
    'live',
    600,
    now() - interval '30 minutes',
    now() - interval '5 minutes',
    5,
    'names',
    'published',
    '11111111-1111-1111-1111-111111112001'
);

do $$
declare
    i integer;
    v_uid uuid;
begin
    for i in 1..55 loop
        v_uid := ('11111111-1111-1111-2222-' || lpad(i::text, 12, '0'))::uuid;
        perform pg_temp.create_auth_user(v_uid, 'lb_' || i || '@college.edu');
        update public.profiles
        set role = 'student', status = 'active', name = 'Runner ' || i, branch = 'CSE', year = 2, section = 'A', college_roll = 'LB-' || i
        where id = v_uid;

        -- Distinct strictly decreasing ranks: score 3 with time_taken_sec = i*10
        insert into public.quiz_attempts (
            quiz_id, user_id, started_at, submitted_at, score, total, time_taken_sec,
            violations, counts_for_leaderboard, is_replay, status
        )
        values (
            '33333333-3333-3333-3333-333333332055',
            v_uid,
            now() - interval '29 minutes',
            now() - interval '20 minutes',
            3,
            3,
            i * 10,
            0,
            true,
            false,
            'submitted'
        );
    end loop;

    -- Add excluded attempts on same quiz: replay, forfeit, auto_submitted, unranked
    insert into public.quiz_attempts (quiz_id, user_id, score, total, time_taken_sec, counts_for_leaderboard, is_replay, status)
    values
        ('33333333-3333-3333-3333-333333332055', '11111111-1111-1111-1111-111111112003', 3, 3, 1, true, true, 'submitted'),
        ('33333333-3333-3333-3333-333333332055', '11111111-1111-1111-1111-111111112004', 3, 3, 2, true, false, 'forfeited'),
        ('33333333-3333-3333-3333-333333332055', '11111111-1111-1111-1111-111111112005', 3, 3, 3, true, false, 'auto_submitted'),
        ('33333333-3333-3333-3333-333333332055', '11111111-1111-1111-1111-111111112002', 3, 3, 4, false, false, 'submitted');
end $$;

-- Rank 54 student calls get_leaderboard -> receives 51 rows (top 50 + own row with rank 54)
set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-2222-000000000054","role":"authenticated"}', true);

select is(
    (select count(*)::integer from public.get_leaderboard('33333333-3333-3333-3333-333333332055'::uuid)),
    51,
    'get_leaderboard returns 51 rows (top 50 + outside caller row) and excludes replay/forfeit/auto_submitted/unranked'
);

select is(
    (select rank from public.get_leaderboard('33333333-3333-3333-3333-333333332055'::uuid) where user_id = '11111111-1111-1111-2222-000000000054'::uuid),
    54::bigint,
    'get_leaderboard preserves exact true rank (54) for caller outside top 50'
);

-- Rank 10 student calls get_leaderboard -> receives exactly 50 rows (no duplicate for caller in top 50)
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-2222-000000000010","role":"authenticated"}', true);
select is(
    (select count(*)::integer from public.get_leaderboard('33333333-3333-3333-3333-333333332055'::uuid)),
    50,
    'get_leaderboard returns 50 rows without duplicating a caller already inside top 50'
);

-- Visibility = hidden returns 0 rows
reset role;
update public.quizzes set leaderboard_visibility = 'hidden' where id = '33333333-3333-3333-3333-333333332055';

set local role authenticated;
select is_empty(
    $$select * from public.get_leaderboard('33333333-3333-3333-3333-333333332055'::uuid)$$,
    'get_leaderboard returns 0 rows when leaderboard_visibility is hidden'
);

-- 37-39. Single-signature + security definer + search_path + grants checks for S8a RPCs
select is(
    (
        select count(*)::integer
        from pg_proc p
        where p.pronamespace = 'public'::regnamespace
          and p.proname = any(array[
              'create_quiz', 'update_quiz', 'set_quiz_status', 'delete_quiz',
              'get_server_time', 'start_attempt', 'show_question', 'save_answer',
              'log_violation', 'submit_attempt', 'check_answer', 'get_attempt_review',
              'list_my_attempts', 'get_leaderboard'
          ])
    ),
    14,
    'All 14 live/quiz RPCs exist with exactly one signature each (no overloads)'
);

select is(
    (
        select count(*)::integer
        from pg_proc p
        where p.pronamespace = 'public'::regnamespace
          and p.proname = any(array[
              'create_quiz', 'update_quiz', 'set_quiz_status', 'delete_quiz',
              'get_server_time', 'start_attempt', 'show_question', 'save_answer',
              'log_violation', 'submit_attempt', 'check_answer', 'get_attempt_review',
              'list_my_attempts', 'get_leaderboard'
          ])
          and p.prosecdef = true
          and exists (select 1 from unnest(p.proconfig) c where c in ('search_path=', 'search_path=""'))
          and not has_function_privilege('public', p.oid, 'EXECUTE')
          and not has_function_privilege('anon', p.oid, 'EXECUTE')
          and has_function_privilege('authenticated', p.oid, 'EXECUTE')
    ),
    14,
    'All 14 live/quiz RPCs are security definer with empty search_path and authenticated-only execute'
);

reset role;
select * from finish();
rollback;
