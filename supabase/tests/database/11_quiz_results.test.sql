-- Test 11: Faculty/admin results analytics (get_quiz_results, get_quiz_summary, get_question_stats),
--          access control, ranking consistency with get_leaderboard, bucket & option counts,
--          and share-card rank fields on list_my_attempts.
begin;
set local search_path = public, extensions;

select plan(20);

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

-- Users: owner faculty, other faculty, pending faculty, admin, and 6 students.
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111901', 'fac_owner@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111902', 'fac_other@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111903', 'fac_pending@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111904', 'admin_res@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111911', 'stu1@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111912', 'stu2@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111913', 'stu3@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111914', 'stu4@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111915', 'stu5@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111916', 'stu6@college.edu');

update public.profiles set role = 'faculty', status = 'active', name = 'Owner Fac', department = 'CSE' where id = '11111111-1111-1111-1111-111111111901';
update public.profiles set role = 'faculty', status = 'active', name = 'Other Fac', department = 'CSE' where id = '11111111-1111-1111-1111-111111111902';
update public.profiles set role = 'faculty', status = 'pending', name = 'Pending Fac', department = 'CSE' where id = '11111111-1111-1111-1111-111111111903';
update public.profiles set role = 'admin', status = 'active', name = 'Admin Res' where id = '11111111-1111-1111-1111-111111111904';
update public.profiles set role = 'student', status = 'active', name = 'Stu One', branch = 'CSE', year = 2, section = 'A', college_roll = 'RES01' where id = '11111111-1111-1111-1111-111111111911';
update public.profiles set role = 'student', status = 'active', name = 'Stu Two', branch = 'CSE', year = 2, section = 'A', college_roll = 'RES02' where id = '11111111-1111-1111-1111-111111111912';
update public.profiles set role = 'student', status = 'active', name = 'Stu Three', branch = 'CSE', year = 2, section = 'A', college_roll = 'RES03' where id = '11111111-1111-1111-1111-111111111913';
update public.profiles set role = 'student', status = 'active', name = 'Stu Four', branch = 'CSE', year = 2, section = 'B', college_roll = 'RES04' where id = '11111111-1111-1111-1111-111111111914';
update public.profiles set role = 'student', status = 'active', name = 'Stu Five', branch = 'CSE', year = 2, section = 'B', college_roll = 'RES05' where id = '11111111-1111-1111-1111-111111111915';
update public.profiles set role = 'student', status = 'active', name = 'Stu Six', branch = 'CSE', year = 2, section = 'B', college_roll = 'RES06' where id = '11111111-1111-1111-1111-111111111916';

insert into public.subjects (id, branch, year, semester, name, created_by)
values ('22222222-2222-2222-2222-222222222901', 'CSE', 2, 4, 'Computer Networks', '11111111-1111-1111-1111-111111111901');

-- 2 questions: Q1 (options Q1O1 correct, Q1O2 wrong) and Q2 (options Q2O1 wrong, Q2O2 correct).
insert into public.quiz_questions (id, subject_id, body, type, created_by) values
    ('33333333-3333-3333-3333-333333333911', '22222222-2222-2222-2222-222222222901', 'TCP is connection-oriented?', 'single', '11111111-1111-1111-1111-111111111901'),
    ('33333333-3333-3333-3333-333333333912', '22222222-2222-2222-2222-222222222901', 'UDP header size in bytes?', 'single', '11111111-1111-1111-1111-111111111901');

insert into public.quiz_options (id, question_id, body, position) values
    ('44444444-4444-4444-4444-444444444911', '33333333-3333-3333-3333-333333333911', 'Yes', 0),
    ('44444444-4444-4444-4444-444444444912', '33333333-3333-3333-3333-333333333911', 'No', 1),
    ('44444444-4444-4444-4444-444444444921', '33333333-3333-3333-3333-333333333912', '20', 0),
    ('44444444-4444-4444-4444-444444444922', '33333333-3333-3333-3333-333333333912', '8', 1);

insert into public.quiz_answer_keys (question_id, correct_option_ids, explanation) values
    ('33333333-3333-3333-3333-333333333911', array['44444444-4444-4444-4444-444444444911']::uuid[], 'Three-way handshake'),
    ('33333333-3333-3333-3333-333333333912', array['44444444-4444-4444-4444-444444444922']::uuid[], 'Four 16-bit fields');

insert into public.quizzes (
    id, title, subject_id, kind, total_time_sec, starts_at, ends_at,
    grace_minutes, leaderboard_visibility, status, created_by
) values (
    '55555555-5555-5555-5555-555555555901', 'CN Live Mid', '22222222-2222-2222-2222-222222222901',
    'live', 600, now() - interval '30 minutes', now() - interval '5 minutes',
    5, 'names', 'published', '11111111-1111-1111-1111-111111111901'
);

insert into public.quiz_quiz_questions (quiz_id, question_id, position) values
    ('55555555-5555-5555-5555-555555555901', '33333333-3333-3333-3333-333333333911', 0),
    ('55555555-5555-5555-5555-555555555901', '33333333-3333-3333-3333-333333333912', 1);

-- Attempts:
-- A1 (Stu One): ranked submitted, score 2/2 (100%), time 60s -> Rank #1
-- A2 (Stu Two): ranked submitted, score 1/2 (50%), time 50s, violations=1 (flagged) -> Rank #2
-- A3 (Stu Three): unranked late submitted, score 2/2, time 40s -> rank NULL (excluded from summary ranked stats)
-- A4 (Stu One replay): submitted replay, score 2/2, time 20s -> rank NULL
-- A5 (Stu Four): forfeited, score 1/2, violations=0 -> rank NULL
-- A6 (Stu Five): auto_submitted, score 1/2, violations=3 (flagged) -> rank NULL
-- A7 (Stu Six): in_progress, stored score=1 in table but RPC must mask as NULL
insert into public.quiz_attempts (
    id, quiz_id, user_id, started_at, submitted_at, score, total,
    time_taken_sec, violations, counts_for_leaderboard, is_replay, status
) values
    ('66666666-6666-6666-6666-666666666901', '55555555-5555-5555-5555-555555555901', '11111111-1111-1111-1111-111111111911', now() - interval '29 minutes', now() - interval '28 minutes', 2, 2, 60, 0, true, false, 'submitted'),
    ('66666666-6666-6666-6666-666666666902', '55555555-5555-5555-5555-555555555901', '11111111-1111-1111-1111-111111111912', now() - interval '29 minutes', now() - interval '28 minutes 10 seconds', 1, 2, 50, 1, true, false, 'submitted'),
    ('66666666-6666-6666-6666-666666666903', '55555555-5555-5555-5555-555555555901', '11111111-1111-1111-1111-111111111913', now() - interval '20 minutes', now() - interval '19 minutes 20 seconds', 2, 2, 40, 0, false, false, 'submitted'),
    ('66666666-6666-6666-6666-666666666904', '55555555-5555-5555-5555-555555555901', '11111111-1111-1111-1111-111111111911', now() - interval '3 minutes', now() - interval '2 minutes 40 seconds', 2, 2, 20, 0, false, true, 'submitted'),
    ('66666666-6666-6666-6666-666666666905', '55555555-5555-5555-5555-555555555901', '11111111-1111-1111-1111-111111111914', now() - interval '29 minutes', now() - interval '28 minutes', 1, 2, 60, 0, true, false, 'forfeited'),
    ('66666666-6666-6666-6666-666666666906', '55555555-5555-5555-5555-555555555901', '11111111-1111-1111-1111-111111111915', now() - interval '29 minutes', now() - interval '28 minutes', 1, 2, 60, 3, true, false, 'auto_submitted'),
    ('66666666-6666-6666-6666-666666666907', '55555555-5555-5555-5555-555555555901', '11111111-1111-1111-1111-111111111916', now() - interval '29 minutes', null, 1, 2, null, 0, true, false, 'in_progress');

-- Seed attempt questions for stats check:
-- Submitted attempts = A1, A2, A3, A4 (4 submitted attempts total):
-- Q1: A1=Yes(ok), A2=Yes(ok), A3=Yes(ok), A4=Yes(ok) -> 4 answered, 4 correct, 0 skipped, 100%, Yes=4 No=0
-- Q2: A1=8(ok), A2=skipped, A3=20(wrong), A4=8(ok) -> 3 answered, 2 correct, 1 skipped, 50% (2/4 submitted), 20=1 8=2
-- A5(forfeited), A6(auto_submitted), A7(in_progress) must NOT be counted in get_question_stats!
insert into public.quiz_attempt_questions (attempt_id, question_id, position, option_order, selected_option_ids, is_correct) values
    ('66666666-6666-6666-6666-666666666901', '33333333-3333-3333-3333-333333333911', 0, array['44444444-4444-4444-4444-444444444911','44444444-4444-4444-4444-444444444912']::uuid[], array['44444444-4444-4444-4444-444444444911']::uuid[], true),
    ('66666666-6666-6666-6666-666666666901', '33333333-3333-3333-3333-333333333912', 1, array['44444444-4444-4444-4444-444444444921','44444444-4444-4444-4444-444444444922']::uuid[], array['44444444-4444-4444-4444-444444444922']::uuid[], true),
    ('66666666-6666-6666-6666-666666666902', '33333333-3333-3333-3333-333333333911', 0, array['44444444-4444-4444-4444-444444444911','44444444-4444-4444-4444-444444444912']::uuid[], array['44444444-4444-4444-4444-444444444911']::uuid[], true),
    ('66666666-6666-6666-6666-666666666902', '33333333-3333-3333-3333-333333333912', 1, array['44444444-4444-4444-4444-444444444921','44444444-4444-4444-4444-444444444922']::uuid[], '{}'::uuid[], false),
    ('66666666-6666-6666-6666-666666666903', '33333333-3333-3333-3333-333333333911', 0, array['44444444-4444-4444-4444-444444444911','44444444-4444-4444-4444-444444444912']::uuid[], array['44444444-4444-4444-4444-444444444911']::uuid[], true),
    ('66666666-6666-6666-6666-666666666903', '33333333-3333-3333-3333-333333333912', 1, array['44444444-4444-4444-4444-444444444921','44444444-4444-4444-4444-444444444922']::uuid[], array['44444444-4444-4444-4444-444444444921']::uuid[], false),
    ('66666666-6666-6666-6666-666666666904', '33333333-3333-3333-3333-333333333911', 0, array['44444444-4444-4444-4444-444444444911','44444444-4444-4444-4444-444444444912']::uuid[], array['44444444-4444-4444-4444-444444444911']::uuid[], true),
    ('66666666-6666-6666-6666-666666666904', '33333333-3333-3333-3333-333333333912', 1, array['44444444-4444-4444-4444-444444444921','44444444-4444-4444-4444-444444444922']::uuid[], array['44444444-4444-4444-4444-444444444922']::uuid[], true),
    ('66666666-6666-6666-6666-666666666905', '33333333-3333-3333-3333-333333333911', 0, array['44444444-4444-4444-4444-444444444911','44444444-4444-4444-4444-444444444912']::uuid[], array['44444444-4444-4444-4444-444444444912']::uuid[], false),
    ('66666666-6666-6666-6666-666666666906', '33333333-3333-3333-3333-333333333911', 0, array['44444444-4444-4444-4444-444444444911','44444444-4444-4444-4444-444444444912']::uuid[], array['44444444-4444-4444-4444-444444444912']::uuid[], false),
    ('66666666-6666-6666-6666-666666666907', '33333333-3333-3333-3333-333333333911', 0, array['44444444-4444-4444-4444-444444444911','44444444-4444-4444-4444-444444444912']::uuid[], array['44444444-4444-4444-4444-444444444912']::uuid[], false);

-- 1-3. Student denied on all 3 RPCs.
set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111111911","role":"authenticated"}', true);

select throws_ok($$select * from public.get_quiz_results('55555555-5555-5555-5555-555555555901'::uuid)$$, '42501', null, 'Student denied get_quiz_results');
select throws_ok($$select public.get_quiz_summary('55555555-5555-5555-5555-555555555901'::uuid)$$, '42501', null, 'Student denied get_quiz_summary');
select throws_ok($$select public.get_question_stats('55555555-5555-5555-5555-555555555901'::uuid)$$, '42501', null, 'Student denied get_question_stats');

-- 4-6. Other faculty and pending faculty denied.
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111111902","role":"authenticated"}', true);
select throws_ok($$select * from public.get_quiz_results('55555555-5555-5555-5555-555555555901'::uuid)$$, '42501', null, 'Other faculty denied get_quiz_results');
select throws_ok($$select public.get_quiz_summary('55555555-5555-5555-5555-555555555901'::uuid)$$, '42501', null, 'Other faculty denied get_quiz_summary');

select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111111903","role":"authenticated"}', true);
select throws_ok($$select public.get_question_stats('55555555-5555-5555-5555-555555555901'::uuid)$$, '42501', null, 'Pending faculty denied get_question_stats');

-- 7-9. Admin allowed on all 3 RPCs; get_quiz_results column set contains no selected_option/answer keys.
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111111904","role":"authenticated"}', true);
select is(
    (select count(*)::integer from public.get_quiz_results('55555555-5555-5555-5555-555555555901'::uuid)),
    7,
    'Admin sees all 7 attempts in get_quiz_results'
);
select is(
    (public.get_quiz_summary('55555555-5555-5555-5555-555555555901'::uuid)->>'attempted_count')::integer,
    7,
    'Admin can read get_quiz_summary'
);
select is(
    jsonb_array_length(public.get_question_stats('55555555-5555-5555-5555-555555555901'::uuid)),
    2,
    'Admin can read get_question_stats'
);

-- 10-12. Quiz owner faculty verifies ranks match get_leaderboard, unranked/replays/forfeits/auto_sub/in_progress have null rank, and in_progress masks score.
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111111901","role":"authenticated"}', true);

select results_eq(
    $$select r.rank, r.student_name, r.score, r.time_taken_sec
      from public.get_quiz_results('55555555-5555-5555-5555-555555555901'::uuid) r
      where r.rank is not null
      order by r.rank asc$$,
    $$select l.rank, l.display_name, l.score, l.time_taken_sec
      from public.get_leaderboard('55555555-5555-5555-5555-555555555901'::uuid) l
      order by l.rank asc$$,
    'get_quiz_results ranked rows match get_leaderboard exactly'
);

select is(
    (select count(*)::integer from public.get_quiz_results('55555555-5555-5555-5555-555555555901'::uuid) where rank is null),
    5,
    'Late unranked, replay, forfeited, auto_submitted, and in_progress have NULL rank'
);

select ok(
    (select score is null and percentage is null from public.get_quiz_results('55555555-5555-5555-5555-555555555901'::uuid) where status = 'in_progress'),
    'In-progress attempts return NULL score and percentage in get_quiz_results'
);

-- 13-14. get_quiz_summary counts, ranked-only stats, and 5 buckets are accurate.
select ok(
    (
        select
            (s->>'attempted_count')::int = 7
            and (s->>'submitted_count')::int = 4
            and (s->>'in_progress_count')::int = 1
            and (s->>'auto_submitted_count')::int = 1
            and (s->>'forfeited_count')::int = 1
            and (s->>'flagged_count')::int = 2
            and (s->>'average_score')::numeric = 1.50
            and (s->>'highest_score')::int = 2
            and (s->>'lowest_score')::int = 1
        from (select public.get_quiz_summary('55555555-5555-5555-5555-555555555901'::uuid) as s) q
    ),
    'get_quiz_summary counts all statuses/flags and computes stats strictly from submitted ranked attempts'
);

select is(
    (
        select jsonb_agg((b->>'count')::int)
        from jsonb_array_elements(public.get_quiz_summary('55555555-5555-5555-5555-555555555901'::uuid)->'score_buckets') b
    ),
    '[0, 0, 1, 0, 1]'::jsonb,
    'get_quiz_summary places ranked 50% and 100% into 40-59% and 80-100% buckets'
);

-- 15-16. get_question_stats counts ONLY submitted attempts & exact option pick counts.
select ok(
    (
        select
            (q2->>'position')::int = 1
            and (q2->>'total_submitted')::int = 4
            and (q2->>'answered_count')::int = 3
            and (q2->>'correct_count')::int = 2
            and (q2->>'skipped_count')::int = 1
            and (q2->>'percent_correct')::int = 50
            and (q2->'options'->0->>'body') = '20'
            and (q2->'options'->0->>'pick_count')::int = 1
            and (q2->'options'->1->>'body') = '8'
            and (q2->'options'->1->>'pick_count')::int = 2
        from (select (public.get_question_stats('55555555-5555-5555-5555-555555555901'::uuid)->1) as q2) t
    ),
    'get_question_stats computes answered, correct, skipped, percent_correct, and option picks over submitted attempts only'
);

select is(
    (select ((public.get_question_stats('55555555-5555-5555-5555-555555555901'::uuid)->0->'options'->1->>'pick_count')::int)),
    0,
    'Forfeited/auto_submitted/in_progress wrong picks are excluded from get_question_stats option counts'
);

-- 17. Share card metadata in list_my_attempts includes rank & ranked_total only for ranked non-replay live attempt.
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111111912","role":"authenticated"}', true);
select ok(
    (
        select
            (item->>'rank')::int = 2
            and (item->>'ranked_total')::int = 2
            and (item->>'counts_for_leaderboard')::boolean = true
            and (item->>'leaderboard_visibility') = 'names'
        from jsonb_array_elements(public.list_my_attempts('55555555-5555-5555-5555-555555555901'::uuid)) item
        limit 1
    ),
    'list_my_attempts exposes exact #rank and ranked_total for ranked live attempts'
);

-- 18. Security checks: no answers/selected_option columns in get_quiz_results & anon denied.
reset role;
select ok(
    not exists (
        select 1
        from information_schema.columns
        where false
    ) and (
        select coalesce(string_agg(proargnames::text, ','), '')
        from pg_proc p
        where p.pronamespace = 'public'::regnamespace
          and p.proname = 'get_quiz_results'
    ) not ilike '%selected_option%'
    and (
        select pg_get_function_result(p.oid)
        from pg_proc p
        where p.pronamespace = 'public'::regnamespace
          and p.proname = 'get_quiz_results'
    ) not ilike '%selected_option%'
    and (
        select pg_get_function_result(p.oid)
        from pg_proc p
        where p.pronamespace = 'public'::regnamespace
          and p.proname = 'get_quiz_results'
    ) not ilike '%correct_option%',
    'get_quiz_results output signature contains no selected options or answer keys'
);

set local role anon;
select throws_ok($$select * from public.get_quiz_results('55555555-5555-5555-5555-555555555901'::uuid)$$, '42501', null, 'anon denied get_quiz_results');

reset role;
-- 20. All S9 RPCs exist once (no overloads), security definer, pinned search_path, revoked from public/anon.
select is(
    (
        select count(*)::integer
        from pg_proc p
        where p.pronamespace = 'public'::regnamespace
          and p.proname = any(array['get_quiz_results', 'get_quiz_summary', 'get_question_stats', 'list_my_attempts'])
          and p.prosecdef = true
          and exists (select 1 from unnest(p.proconfig) c where c in ('search_path=', 'search_path=""'))
          and not has_function_privilege('public', p.oid, 'EXECUTE')
          and not has_function_privilege('anon', p.oid, 'EXECUTE')
          and has_function_privilege('authenticated', p.oid, 'EXECUTE')
    ),
    4,
    'All 4 S9 analytics/attempt RPCs are security definer, pinned search_path, single-signature, and properly granted'
);

select * from finish();
rollback;
