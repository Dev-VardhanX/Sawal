-- Migration: 20261206000007_review_leaderboard_functions.sql
-- Concern: Answer checking, live leaderboard, and faculty/admin quiz results RPCs.

-- RPC: check_answer
-- Caller: any active user.
-- Why: returns whether the chosen option is correct plus explanation, ONLY when the
--      question belongs to a published open quiz or an ended published live quiz,
--      and is NOT part of any active (non-ended) published live quiz.
create or replace function public.check_answer(
    question_id uuid,
    option_id uuid
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
#variable_conflict use_variable
declare
    v_caller_id uuid := auth.uid();
    v_caller public.profiles;
    v_q public.quiz_questions;
    v_ak public.quiz_answer_keys;
    v_now timestamptz := now();
begin
    if v_caller_id is null then
        raise exception 'Authentication required'
            using errcode = '42501';
    end if;

    select p.* into v_caller
    from public.profiles p
    where p.id = v_caller_id;

    if not found or v_caller.status <> 'active' then
        raise exception 'Active account required'
            using errcode = '42501';
    end if;

    if question_id is null or option_id is null then
        raise exception 'question_id and option_id are required'
            using errcode = '22023';
    end if;

    select q.* into v_q
    from public.quiz_questions q
    where q.id = question_id;

    if not found or v_q.removed then
        raise exception 'Question not found'
            using errcode = 'P0002';
    end if;

    if not exists (
        select 1
        from public.quiz_options o
        where o.id = option_id
          and o.question_id = question_id
    ) then
        raise exception 'Option does not belong to this question'
            using errcode = '22023';
    end if;

    -- Block answer checks if this question is in ANY published live quiz that has not ended.
    if exists (
        select 1
        from public.quiz_quiz_questions qq
        join public.quizzes qz on qz.id = qq.quiz_id
        where qq.question_id = question_id
          and qz.kind = 'live'
          and qz.status = 'published'
          and qz.ends_at > v_now
    ) then
        raise exception 'Answers are not available until the live quiz ends'
            using errcode = '42501';
    end if;

    -- Require the question to be part of at least one published open quiz or ended published live quiz.
    if not exists (
        select 1
        from public.quiz_quiz_questions qq
        join public.quizzes qz on qz.id = qq.quiz_id
        where qq.question_id = question_id
          and qz.status = 'published'
          and (
              qz.kind = 'open'
              or (qz.kind = 'live' and qz.ends_at <= v_now)
          )
    ) then
        raise exception 'Answers are only available for published open quizzes or ended live quizzes'
            using errcode = '42501';
    end if;

    select ak.* into v_ak
    from public.quiz_answer_keys ak
    where ak.question_id = question_id;

    if not found then
        raise exception 'Answer key not found'
            using errcode = 'P0002';
    end if;

    return jsonb_build_object(
        'question_id', question_id,
        'selected_option_id', option_id,
        'is_correct', (option_id = any(v_ak.correct_option_ids)),
        'correct_option_ids', v_ak.correct_option_ids,
        'explanation', v_ak.explanation
    );
end;
$$;

-- Helper: formats a display name into initials (e.g. 'Alice Kumar' -> 'A. K.').
-- Caller: private helper used by get_leaderboard only.
-- Why: enforces leaderboard_visibility = 'initials' consistently on the server.
create or replace function private.format_initials(p_name text)
returns text
language sql
immutable
set search_path = ''
as $$
    select coalesce(
        string_agg(upper(left(part, 1)) || '.', ' '),
        ''
    )
    from regexp_split_to_table(btrim(coalesce(p_name, '')), '\s+') as part
    where part <> '';
$$;

revoke all on function private.format_initials(text) from public, anon, authenticated;

-- RPC: get_leaderboard
-- Caller: active user.
-- Why: returns ranked finalized attempts for a published live quiz, excluding replays,
--      unranked attempts, forfeited attempts, and violation auto-submitted attempts,
--      ordered by score desc then time_taken_sec asc, while respecting
--      leaderboard_visibility (names, initials, hidden — returning 0 rows when hidden).
create or replace function public.get_leaderboard(quiz_id uuid)
returns table (
    rank bigint,
    user_id uuid,
    display_name text,
    score integer,
    total integer,
    time_taken_sec integer,
    submitted_at timestamptz
)
language plpgsql
security definer
stable
set search_path = ''
as $$
#variable_conflict use_variable
declare
    v_caller_id uuid := auth.uid();
    v_caller public.profiles;
    v_quiz public.quizzes;
begin
    if v_caller_id is null then
        raise exception 'Authentication required'
            using errcode = '42501';
    end if;

    select p.* into v_caller
    from public.profiles p
    where p.id = v_caller_id;

    if not found or v_caller.status <> 'active' then
        raise exception 'Active account required'
            using errcode = '42501';
    end if;

    if quiz_id is null then
        raise exception 'quiz_id is required'
            using errcode = '22023';
    end if;

    select qz.* into v_quiz
    from public.quizzes qz
    where qz.id = quiz_id;

    if not found then
        raise exception 'Quiz not found'
            using errcode = 'P0002';
    end if;

    if v_quiz.status <> 'published'
       and not (v_caller.role = 'admin' or (v_caller.role = 'faculty' and v_quiz.created_by = v_caller_id)) then
        raise exception 'Quiz is not published'
            using errcode = '42501';
    end if;

    if v_quiz.kind <> 'live' then
        raise exception 'Leaderboard is only available for live quizzes'
            using errcode = '22023';
    end if;

    if v_quiz.leaderboard_visibility = 'hidden' then
        return;
    end if;

    return query
    select
        rank() over (order by a.score desc, a.time_taken_sec asc) as rank,
        case
            when v_quiz.leaderboard_visibility = 'names' or a.user_id = v_caller_id then a.user_id
            else null::uuid
        end as user_id,
        case
            when v_quiz.leaderboard_visibility = 'names' then p.name
            when v_quiz.leaderboard_visibility = 'initials' then private.format_initials(p.name)
            else null::text
        end as display_name,
        a.score,
        a.total,
        a.time_taken_sec,
        a.submitted_at
    from public.quiz_attempts a
    join public.profiles p on p.id = a.user_id
    where a.quiz_id = quiz_id
      and a.counts_for_leaderboard = true
      and a.is_replay = false
      and a.status = 'submitted'
    order by a.score desc, a.time_taken_sec asc, a.submitted_at asc;
end;
$$;

-- RPC: get_quiz_results
-- Caller: quiz-owning active faculty or active admin only.
-- Why: returns all attempts (live/open and replays) with student identity, score,
--      time, violation count, and eligibility flags for faculty review and PDF export.
create or replace function public.get_quiz_results(quiz_id uuid)
returns table (
    attempt_id uuid,
    user_id uuid,
    student_name text,
    college_roll text,
    branch text,
    year smallint,
    section text,
    score integer,
    total integer,
    time_taken_sec integer,
    violations integer,
    counts_for_leaderboard boolean,
    is_replay boolean,
    status public.attempt_status,
    started_at timestamptz,
    submitted_at timestamptz
)
language plpgsql
security definer
stable
set search_path = ''
as $$
#variable_conflict use_variable
declare
    v_caller_id uuid := auth.uid();
    v_caller public.profiles;
    v_quiz public.quizzes;
begin
    if v_caller_id is null then
        raise exception 'Authentication required'
            using errcode = '42501';
    end if;

    select p.* into v_caller
    from public.profiles p
    where p.id = v_caller_id;

    if not found or v_caller.status <> 'active' or v_caller.role not in ('faculty', 'admin') then
        raise exception 'Only active faculty or admins can view quiz results'
            using errcode = '42501';
    end if;

    if quiz_id is null then
        raise exception 'quiz_id is required'
            using errcode = '22023';
    end if;

    select qz.* into v_quiz
    from public.quizzes qz
    where qz.id = quiz_id;

    if not found then
        raise exception 'Quiz not found'
            using errcode = 'P0002';
    end if;

    if v_caller.role = 'faculty' and v_quiz.created_by <> v_caller_id then
        raise exception 'Faculty can only view results for their own quizzes'
            using errcode = '42501';
    end if;

    return query
    select
        a.id as attempt_id,
        a.user_id,
        p.name as student_name,
        p.college_roll,
        p.branch,
        p.year,
        p.section,
        a.score,
        a.total,
        a.time_taken_sec,
        a.violations,
        a.counts_for_leaderboard,
        a.is_replay,
        a.status,
        a.started_at,
        a.submitted_at
    from public.quiz_attempts a
    join public.profiles p on p.id = a.user_id
    where a.quiz_id = quiz_id
    order by
        a.is_replay asc,
        a.score desc nulls last,
        a.time_taken_sec asc nulls last,
        a.started_at desc;
end;
$$;

revoke all on function public.check_answer(uuid, uuid) from public, anon;
revoke all on function public.get_leaderboard(uuid) from public, anon;
revoke all on function public.get_quiz_results(uuid) from public, anon;

grant execute on function public.check_answer(uuid, uuid) to authenticated;
grant execute on function public.get_leaderboard(uuid) to authenticated;
grant execute on function public.get_quiz_results(uuid) to authenticated;
