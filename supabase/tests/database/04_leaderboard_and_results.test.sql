-- Test 04: get_leaderboard (ranking, exclusions, visibility) and get_quiz_results (ownership & admin access).
begin;
set local search_path = public, extensions, pgtap;

select plan(13);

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

-- Users: 4 students, 2 faculty, 1 admin.
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111401', 'a@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111402', 'b@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111403', 'c@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111404', 'd@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111405', 'ownerfac@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111406', 'otherfac@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111407', 'admin@college.edu');

update public.profiles set role = 'student', status = 'active', name = 'Alice Kumar', branch = 'CSE', year = 2, section = 'A', college_roll = 'R401' where id = '11111111-1111-1111-1111-111111111401';
update public.profiles set role = 'student', status = 'active', name = 'Bob Verma', branch = 'CSE', year = 2, section = 'A', college_roll = 'R402' where id = '11111111-1111-1111-1111-111111111402';
update public.profiles set role = 'student', status = 'active', name = 'Cara Singh', branch = 'CSE', year = 2, section = 'B', college_roll = 'R403' where id = '11111111-1111-1111-1111-111111111403';
update public.profiles set role = 'student', status = 'active', name = 'Dan Patel', branch = 'CSE', year = 2, section = 'B', college_roll = 'R404' where id = '11111111-1111-1111-1111-111111111404';
update public.profiles set role = 'faculty', status = 'active', name = 'Owner Faculty', department = 'CSE' where id = '11111111-1111-1111-1111-111111111405';
update public.profiles set role = 'faculty', status = 'active', name = 'Other Faculty', department = 'CSE' where id = '11111111-1111-1111-1111-111111111406';
update public.profiles set role = 'admin', status = 'active', name = 'Admin User' where id = '11111111-1111-1111-1111-111111111407';

insert into public.subjects (id, branch, year, semester, name, created_by)
values ('22222222-2222-2222-2222-222222222401', 'CSE', 2, 4, 'Data Structures', '11111111-1111-1111-1111-111111111405');

insert into public.quizzes (
    id, title, subject_id, kind, total_time_sec, starts_at, ends_at,
    grace_minutes, leaderboard_visibility, status, created_by
)
values (
    '33333333-3333-3333-3333-333333333401',
    'DSA Live Quiz',
    '22222222-2222-2222-2222-222222222401',
    'live',
    600,
    now() - interval '30 minutes',
    now() - interval '5 minutes',
    5,
    'names',
    'published',
    '11111111-1111-1111-1111-111111111405'
);

select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111408', 'e@college.edu');
select pg_temp.create_auth_user('11111111-1111-1111-1111-111111111409', 'f@college.edu');

update public.profiles set role = 'student', status = 'active', name = 'Student Forfeit', branch = 'CSE', year = 2, section = 'B', college_roll = 'R408' where id = '11111111-1111-1111-1111-111111111408';
update public.profiles set role = 'student', status = 'active', name = 'Student AutoSub', branch = 'CSE', year = 2, section = 'B', college_roll = 'R409' where id = '11111111-1111-1111-1111-111111111409';

-- Seed deterministic attempts directly as postgres:
-- Alice: score 8, time 120s, ranked -> should be #2
-- Bob:   score 8, time 90s,  ranked -> should be #1 (tie-break by time asc)
-- Cara:  score 10, time 50s, unranked (joined late) -> excluded from leaderboard
-- Dan:   score 10, time 40s, replay -> excluded from leaderboard
-- Alice replay: score 10, time 30s, is_replay=true -> excluded from leaderboard
-- Forfeit student: score 10, time 25s, counts_for_leaderboard=true, status='forfeited' -> excluded
-- AutoSub student: score 10, time 20s, counts_for_leaderboard=true, status='auto_submitted' -> excluded
insert into public.quiz_attempts (quiz_id, user_id, started_at, submitted_at, score, total, time_taken_sec, violations, counts_for_leaderboard, is_replay, status)
values
    ('33333333-3333-3333-3333-333333333401', '11111111-1111-1111-1111-111111111401', now() - interval '29 minutes', now() - interval '27 minutes', 8, 10, 120, 0, true, false, 'submitted'),
    ('33333333-3333-3333-3333-333333333401', '11111111-1111-1111-1111-111111111402', now() - interval '29 minutes', now() - interval '27 minutes 30 seconds', 8, 10, 90, 1, true, false, 'submitted'),
    ('33333333-3333-3333-3333-333333333401', '11111111-1111-1111-1111-111111111403', now() - interval '20 minutes', now() - interval '19 minutes 10 seconds', 10, 10, 50, 0, false, false, 'submitted'),
    ('33333333-3333-3333-3333-333333333401', '11111111-1111-1111-1111-111111111404', now() - interval '3 minutes', now() - interval '2 minutes 20 seconds', 10, 10, 40, 0, false, true, 'submitted'),
    ('33333333-3333-3333-3333-333333333401', '11111111-1111-1111-1111-111111111401', now() - interval '2 minutes', now() - interval '1 minute 30 seconds', 10, 10, 30, 0, true, true, 'submitted'),
    ('33333333-3333-3333-3333-333333333401', '11111111-1111-1111-1111-111111111408', now() - interval '29 minutes', now() - interval '28 minutes 35 seconds', 10, 10, 25, 0, true, false, 'forfeited'),
    ('33333333-3333-3333-3333-333333333401', '11111111-1111-1111-1111-111111111409', now() - interval '29 minutes', now() - interval '28 minutes 40 seconds', 10, 10, 20, 3, true, false, 'auto_submitted');

-- 1-3. Active student calls get_leaderboard with visibility = 'names'.
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111401","role":"authenticated"}',
    true
);

select is(
    (select count(*)::integer from public.get_leaderboard('33333333-3333-3333-3333-333333333401'::uuid)),
    2,
    'get_leaderboard excludes replays, unranked, forfeited, and violation auto_submitted attempts'
);

select results_eq(
    $$select rank, display_name, score, time_taken_sec from public.get_leaderboard('33333333-3333-3333-3333-333333333401'::uuid)$$,
    $$values (1::bigint, 'Bob Verma'::text, 8, 90), (2::bigint, 'Alice Kumar'::text, 8, 120)$$,
    'get_leaderboard orders by score desc then time_taken_sec asc with full names'
);

-- 4. Visibility = 'initials' masks names to initials and hides peer user_id.
reset role;
update public.quizzes set leaderboard_visibility = 'initials' where id = '33333333-3333-3333-3333-333333333401';

set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111401","role":"authenticated"}',
    true
);
select results_eq(
    $$select rank, display_name, (user_id is null) as peer_id_hidden from public.get_leaderboard('33333333-3333-3333-3333-333333333401'::uuid)$$,
    $$values (1::bigint, 'B. V.'::text, true), (2::bigint, 'A. K.'::text, false)$$,
    'get_leaderboard respects leaderboard_visibility=initials and hides peer user_id'
);

-- 5. Visibility = 'hidden' returns empty set.
reset role;
update public.quizzes set leaderboard_visibility = 'hidden' where id = '33333333-3333-3333-3333-333333333401';

set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111401","role":"authenticated"}',
    true
);
select is_empty(
    $$select * from public.get_leaderboard('33333333-3333-3333-3333-333333333401'::uuid)$$,
    'get_leaderboard returns no rows when leaderboard_visibility=hidden'
);

-- 6. Student cannot call get_quiz_results.
select throws_ok(
    $$select * from public.get_quiz_results('33333333-3333-3333-3333-333333333401'::uuid)$$,
    '42501',
    null,
    'Student cannot call get_quiz_results'
);

-- 7. Other faculty (non-owner) cannot call get_quiz_results.
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111406","role":"authenticated"}',
    true
);
select throws_ok(
    $$select * from public.get_quiz_results('33333333-3333-3333-3333-333333333401'::uuid)$$,
    '42501',
    null,
    'Faculty cannot call get_quiz_results on another faculty member quiz'
);

-- 8-10. Quiz owner faculty sees all 5 attempts, with non-replays first and flags intact.
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111405","role":"authenticated"}',
    true
);
select is(
    (select count(*)::integer from public.get_quiz_results('33333333-3333-3333-3333-333333333401'::uuid)),
    7,
    'Quiz owner faculty sees all attempts including replays, forfeited, and auto_submitted in get_quiz_results'
);
select is(
    (select college_roll from public.get_quiz_results('33333333-3333-3333-3333-333333333401'::uuid) limit 1),
    'R409',
    'get_quiz_results returns highest non-replay attempt first with college_roll'
);
select is(
    (select count(*)::integer from public.get_quiz_results('33333333-3333-3333-3333-333333333401'::uuid) where is_replay = true),
    2,
    'get_quiz_results flags replay attempts separately'
);

-- 11. Admin can call get_quiz_results on any quiz.
set local role authenticated;
select set_config(
    'request.jwt.claims',
    '{"sub":"11111111-1111-1111-1111-111111111407","role":"authenticated"}',
    true
);
select is(
    (select count(*)::integer from public.get_quiz_results('33333333-3333-3333-3333-333333333401'::uuid)),
    7,
    'Active admin sees all attempts in get_quiz_results'
);

-- 12. Verify anon role has no execute permission on security-definer RPCs.
set local role anon;
select throws_ok(
    $$select public.complete_profile('Anon', 'CSE', 1, 'A', 'R999')$$,
    '42501',
    null,
    'anon cannot execute complete_profile'
);

reset role;

-- 13-14. Verify submit_attempt has no overloads and every public RPC is security definer,
--        pins search_path='', and revokes execute from public and anon.
select is(
    (
        select count(*)::integer
        from pg_proc p
        where p.pronamespace = 'public'::regnamespace
          and p.proname = 'submit_attempt'
    ),
    1,
    'submit_attempt exists as a single function with no overloads'
);

select is(
    (
        select count(*)::integer
        from pg_proc p
        where p.pronamespace = 'public'::regnamespace
          and p.proname = any(array[
              'complete_profile', 'request_faculty', 'review_faculty', 'set_role',
              'create_question', 'update_question',
              'start_attempt', 'save_answer', 'log_violation', 'submit_attempt',
              'check_answer', 'get_leaderboard', 'get_quiz_results'
          ])
          and p.prosecdef = true
          and exists (select 1 from unnest(p.proconfig) c where c in ('search_path=', 'search_path=""'))
          and not has_function_privilege('public', p.oid, 'EXECUTE')
          and not has_function_privilege('anon', p.oid, 'EXECUTE')
    ),
    13,
    'All 13 public RPCs are security definer with empty search_path and revoked from public and anon'
);
select * from finish();
rollback;
