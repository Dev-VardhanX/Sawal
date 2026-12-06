-- Migration: 20261206000015_quiz_results.sql
-- Concern: Faculty/admin quiz results analytics, summary buckets, per-question option stats,
--          and share-card ranking metadata in list_my_attempts.

-- ---------------------------------------------------------------------------
-- 1. RPC: get_quiz_results(quiz_id)
-- ---------------------------------------------------------------------------

drop function if exists public.get_quiz_results(uuid);

-- RPC: get_quiz_results
-- Caller: quiz-owning active faculty or active admin only.
-- Why: returns one row per attempt with student identity, kind, status, server score
--      (NULL when in_progress), percentage, duration, violation count, and live rank
--      matching get_leaderboard ordering/eligibility, never exposing selected options or keys.
create or replace function public.get_quiz_results(quiz_id uuid)
returns table (
    attempt_id uuid,
    user_id uuid,
    student_name text,
    college_roll text,
    branch text,
    year smallint,
    section text,
    kind public.quiz_kind,
    is_replay boolean,
    status public.attempt_status,
    score integer,
    total integer,
    percentage integer,
    time_taken_sec integer,
    violations integer,
    counts_for_leaderboard boolean,
    started_at timestamptz,
    submitted_at timestamptz,
    rank bigint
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
    with base as (
        select
            a.id as attempt_id,
            a.user_id,
            p.name as student_name,
            p.college_roll,
            p.branch,
            p.year,
            p.section,
            v_quiz.kind as kind,
            a.is_replay,
            a.status,
            case
                when a.status = 'in_progress' then null::integer
                else a.score
            end as score,
            a.total,
            case
                when a.status = 'in_progress' then null::integer
                when a.total > 0 then round((coalesce(a.score, 0)::numeric * 100.0) / a.total)::integer
                else 0
            end as percentage,
            a.time_taken_sec,
            a.violations,
            a.counts_for_leaderboard,
            a.started_at,
            a.submitted_at,
            (
                v_quiz.kind = 'live'
                and a.counts_for_leaderboard = true
                and a.is_replay = false
                and a.status = 'submitted'
            ) as is_ranked
        from public.quiz_attempts a
        join public.profiles p on p.id = a.user_id
        where a.quiz_id = quiz_id
    )
    select
        b.attempt_id,
        b.user_id,
        b.student_name,
        b.college_roll,
        b.branch,
        b.year,
        b.section,
        b.kind,
        b.is_replay,
        b.status,
        b.score,
        b.total,
        b.percentage,
        b.time_taken_sec,
        b.violations,
        b.counts_for_leaderboard,
        b.started_at,
        b.submitted_at,
        case
            when b.is_ranked then
                rank() over (
                    partition by b.is_ranked
                    order by b.score desc, b.time_taken_sec asc
                )
            else null::bigint
        end as rank
    from base b
    order by
        b.is_replay asc,
        b.score desc nulls last,
        b.time_taken_sec asc nulls last,
        b.started_at desc;
end;
$$;

-- ---------------------------------------------------------------------------
-- 2. RPC: get_quiz_summary(quiz_id)
-- ---------------------------------------------------------------------------

-- RPC: get_quiz_summary
-- Caller: quiz-owning active faculty or active admin only.
-- Why: returns attempt status/flag counts, average/highest/lowest score across submitted
--      ranked attempts (or submitted attempts for open quizzes), and 5 percentage buckets.
create or replace function public.get_quiz_summary(quiz_id uuid)
returns jsonb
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
    v_subject_name text;
    v_attempted integer := 0;
    v_submitted integer := 0;
    v_in_progress integer := 0;
    v_auto_submitted integer := 0;
    v_forfeited integer := 0;
    v_flagged integer := 0;
    v_avg_score numeric;
    v_avg_pct numeric;
    v_high_score integer;
    v_low_score integer;
    v_total_marks integer;
    v_b0 integer := 0;
    v_b1 integer := 0;
    v_b2 integer := 0;
    v_b3 integer := 0;
    v_b4 integer := 0;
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

    select s.name into v_subject_name
    from public.subjects s
    where s.id = v_quiz.subject_id;

    select count(*)::integer into v_total_marks
    from public.quiz_quiz_questions qq
    where qq.quiz_id = quiz_id;

    select
        count(*)::integer,
        count(*) filter (where a.status = 'submitted')::integer,
        count(*) filter (where a.status = 'in_progress')::integer,
        count(*) filter (where a.status = 'auto_submitted')::integer,
        count(*) filter (where a.status = 'forfeited')::integer,
        count(*) filter (where a.violations > 0)::integer
    into
        v_attempted,
        v_submitted,
        v_in_progress,
        v_auto_submitted,
        v_forfeited,
        v_flagged
    from public.quiz_attempts a
    where a.quiz_id = quiz_id;

    with eligible as (
        select
            a.score,
            a.total,
            case
                when a.total > 0 then round((coalesce(a.score, 0)::numeric * 100.0) / a.total)::integer
                else 0
            end as pct
        from public.quiz_attempts a
        where a.quiz_id = quiz_id
          and a.status = 'submitted'
          and (
              (v_quiz.kind = 'live' and a.counts_for_leaderboard = true and a.is_replay = false)
              or (v_quiz.kind = 'open')
          )
    )
    select
        round(avg(e.score), 2),
        round(avg(e.pct), 1),
        max(e.score),
        min(e.score),
        count(*) filter (where e.pct between 0 and 19)::integer,
        count(*) filter (where e.pct between 20 and 39)::integer,
        count(*) filter (where e.pct between 40 and 59)::integer,
        count(*) filter (where e.pct between 60 and 79)::integer,
        count(*) filter (where e.pct >= 80)::integer
    into
        v_avg_score,
        v_avg_pct,
        v_high_score,
        v_low_score,
        v_b0,
        v_b1,
        v_b2,
        v_b3,
        v_b4
    from eligible e;

    return jsonb_build_object(
        'quiz_id', v_quiz.id,
        'quiz_title', v_quiz.title,
        'subject_name', coalesce(v_subject_name, ''),
        'kind', v_quiz.kind,
        'starts_at', v_quiz.starts_at,
        'ends_at', v_quiz.ends_at,
        'total_marks', v_total_marks,
        'attempted_count', v_attempted,
        'submitted_count', v_submitted,
        'in_progress_count', v_in_progress,
        'auto_submitted_count', v_auto_submitted,
        'forfeited_count', v_forfeited,
        'flagged_count', v_flagged,
        'average_score', v_avg_score,
        'average_percentage', v_avg_pct,
        'highest_score', v_high_score,
        'lowest_score', v_low_score,
        'score_buckets', jsonb_build_array(
            jsonb_build_object('label', '0-19%', 'min_pct', 0, 'max_pct', 19, 'count', v_b0),
            jsonb_build_object('label', '20-39%', 'min_pct', 20, 'max_pct', 39, 'count', v_b1),
            jsonb_build_object('label', '40-59%', 'min_pct', 40, 'max_pct', 59, 'count', v_b2),
            jsonb_build_object('label', '60-79%', 'min_pct', 60, 'max_pct', 79, 'count', v_b3),
            jsonb_build_object('label', '80-100%', 'min_pct', 80, 'max_pct', 100, 'count', v_b4)
        )
    );
end;
$$;

-- ---------------------------------------------------------------------------
-- 3. RPC: get_question_stats(quiz_id)
-- ---------------------------------------------------------------------------

-- RPC: get_question_stats
-- Caller: quiz-owning active faculty or active admin only.
-- Why: returns per-question answer, correct, skipped counts and option pick counts across
--      submitted attempts in quiz order, without exposing answer keys.
create or replace function public.get_question_stats(quiz_id uuid)
returns jsonb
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

    return coalesce((
        select jsonb_agg(
            jsonb_build_object(
                'question_id', qstats.question_id,
                'position', qstats.position,
                'body', qstats.body,
                'removed', qstats.removed,
                'total_submitted', qstats.total_submitted,
                'answered_count', qstats.answered_count,
                'correct_count', qstats.correct_count,
                'skipped_count', qstats.skipped_count,
                'percent_correct', qstats.percent_correct,
                'options', qstats.options
            )
            order by qstats.position asc
        )
        from (
            select
                qq.question_id,
                qq.position,
                q.body,
                q.removed,
                count(aq.attempt_id)::integer as total_submitted,
                count(aq.attempt_id) filter (
                    where coalesce(cardinality(aq.selected_option_ids), 0) > 0
                )::integer as answered_count,
                count(aq.attempt_id) filter (
                    where coalesce(aq.is_correct, false) = true
                )::integer as correct_count,
                count(aq.attempt_id) filter (
                    where coalesce(cardinality(aq.selected_option_ids), 0) = 0
                )::integer as skipped_count,
                case
                    when count(aq.attempt_id) > 0 then
                        round(
                            (count(aq.attempt_id) filter (where coalesce(aq.is_correct, false) = true)::numeric * 100.0)
                            / count(aq.attempt_id)
                        )::integer
                    else 0
                end as percent_correct,
                coalesce((
                    select jsonb_agg(
                        jsonb_build_object(
                            'option_id', o.id,
                            'body', o.body,
                            'pick_count', (
                                select count(*)::integer
                                from public.quiz_attempt_questions aq2
                                join public.quiz_attempts a2 on a2.id = aq2.attempt_id
                                where a2.quiz_id = quiz_id
                                  and a2.status = 'submitted'
                                  and aq2.question_id = qq.question_id
                                  and o.id = any(aq2.selected_option_ids)
                            )
                        )
                        order by o.position asc
                    )
                    from public.quiz_options o
                    where o.question_id = qq.question_id
                ), '[]'::jsonb) as options
            from public.quiz_quiz_questions qq
            join public.quiz_questions q on q.id = qq.question_id
            left join public.quiz_attempts a
                on a.quiz_id = quiz_id
               and a.status = 'submitted'
            left join public.quiz_attempt_questions aq
                on aq.attempt_id = a.id
               and aq.question_id = qq.question_id
            where qq.quiz_id = quiz_id
            group by qq.question_id, qq.position, q.body, q.removed
        ) qstats
    ), '[]'::jsonb);
end;
$$;

-- ---------------------------------------------------------------------------
-- 4. RPC update: list_my_attempts(quiz_id) adds rank/visibility for Share Card
-- ---------------------------------------------------------------------------

-- RPC: list_my_attempts
-- Caller: active signed-in user (own attempts only).
-- Why: includes counts_for_leaderboard, leaderboard_visibility, rank, and ranked_total
--      for eligible ranked live attempts so student share cards show exact '#rank of N'.
create or replace function public.list_my_attempts(quiz_id uuid default null)
returns jsonb
language plpgsql
security definer
stable
set search_path = ''
as $$
#variable_conflict use_variable
declare
    v_caller_id uuid := auth.uid();
    v_caller public.profiles;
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

    return coalesce((
        select jsonb_agg(
            jsonb_build_object(
                'id', t.id,
                'quiz_id', t.quiz_id,
                'quiz_title', t.quiz_title,
                'subject_name', t.subject_name,
                'quiz_kind', t.quiz_kind,
                'status', t.status,
                'score', t.score,
                'total', t.total,
                'started_at', t.started_at,
                'submitted_at', t.submitted_at,
                'is_replay', t.is_replay,
                'can_review', t.can_review,
                'counts_for_leaderboard', t.counts_for_leaderboard,
                'leaderboard_visibility', t.leaderboard_visibility,
                'rank', t.rank,
                'ranked_total', t.ranked_total
            )
            order by coalesce(t.submitted_at, t.started_at) desc, t.started_at desc
        )
        from (
            select
                a.id,
                a.quiz_id,
                qz.title as quiz_title,
                s.name as subject_name,
                qz.kind as quiz_kind,
                a.status,
                a.score,
                a.total,
                a.started_at,
                a.submitted_at,
                a.is_replay,
                (
                    a.status in ('submitted', 'auto_submitted', 'forfeited')
                    and (qz.kind = 'open' or v_now > qz.ends_at + interval '30 seconds')
                ) as can_review,
                a.counts_for_leaderboard,
                qz.leaderboard_visibility,
                r.attempt_rank as rank,
                r.ranked_total as ranked_total
            from public.quiz_attempts a
            join public.quizzes qz on qz.id = a.quiz_id
            join public.subjects s on s.id = qz.subject_id
            left join lateral (
                select
                    ranked_rows.attempt_rank,
                    ranked_rows.ranked_total
                from (
                    select
                        a2.id as ranked_attempt_id,
                        rank() over (order by a2.score desc, a2.time_taken_sec asc) as attempt_rank,
                        count(*) over ()::integer as ranked_total
                    from public.quiz_attempts a2
                    where a2.quiz_id = a.quiz_id
                      and qz.kind = 'live'
                      and qz.leaderboard_visibility <> 'hidden'
                      and a2.counts_for_leaderboard = true
                      and a2.is_replay = false
                      and a2.status = 'submitted'
                ) ranked_rows
                where ranked_rows.ranked_attempt_id = a.id
                  and qz.kind = 'live'
                  and qz.leaderboard_visibility <> 'hidden'
                  and a.counts_for_leaderboard = true
                  and a.is_replay = false
                  and a.status = 'submitted'
            ) r on true
            where a.user_id = v_caller_id
              and (list_my_attempts.quiz_id is null or a.quiz_id = list_my_attempts.quiz_id)
        ) t
    ), '[]'::jsonb);
end;
$$;

-- ---------------------------------------------------------------------------
-- 5. Explicit least-privilege grants
-- ---------------------------------------------------------------------------

revoke all on function public.get_quiz_results(uuid) from public, anon;
revoke all on function public.get_quiz_summary(uuid) from public, anon;
revoke all on function public.get_question_stats(uuid) from public, anon;
revoke all on function public.list_my_attempts(uuid) from public, anon;

grant execute on function public.get_quiz_results(uuid) to authenticated;
grant execute on function public.get_quiz_summary(uuid) to authenticated;
grant execute on function public.get_question_stats(uuid) to authenticated;
grant execute on function public.list_my_attempts(uuid) to authenticated;
