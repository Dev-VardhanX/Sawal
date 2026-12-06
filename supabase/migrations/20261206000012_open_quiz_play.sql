-- Migration: 20261206000012_open_quiz_play.sql
-- Concern: Close gap (a) by restricting direct SELECT on quiz_questions/quiz_options to
--          active faculty/admin only, bind check_answer to an active in_progress attempt,
--          and add get_attempt_review(attempt_id) and list_my_attempts(quiz_id).

-- ---------------------------------------------------------------------------
-- 1. Tighten RLS on quiz_questions and quiz_options (close Known Gap (a))
-- ---------------------------------------------------------------------------

drop policy if exists quiz_questions_select_non_removed_or_admin on public.quiz_questions;
-- Policy: quiz_questions_select_staff_only
-- Who: active admin (all questions) or active faculty (non-removed bank + own removed).
-- Why: students must read questions ONLY via security definer start_attempt /
--      get_attempt_review RPCs so unstarted live/open questions cannot be scraped.
create policy quiz_questions_select_staff_only
    on public.quiz_questions
    for select
    to authenticated
    using (
        private.is_active_admin()
        or (
            private.is_active_faculty()
            and (removed = false or created_by = auth.uid())
        )
    );

drop policy if exists quiz_options_select_visible_questions on public.quiz_options;
-- Policy: quiz_options_select_staff_only
-- Who: active admin or active faculty for visible questions.
-- Why: matches quiz_questions visibility; students read options only via RPCs.
create policy quiz_options_select_staff_only
    on public.quiz_options
    for select
    to authenticated
    using (
        private.is_active_admin()
        or (
            private.is_active_faculty()
            and exists (
                select 1
                from public.quiz_questions q
                where q.id = quiz_options.question_id
                  and (q.removed = false or q.created_by = auth.uid())
            )
        )
    );

-- ---------------------------------------------------------------------------
-- 2. Audit confirmation on start_attempt / save_answer / submit_attempt
-- ---------------------------------------------------------------------------
-- Migration 20261206000006 already enforces:
--   - published quizzes only
--   - open max_attempts checked against caller's attempts
--   - in_progress attempt resumed with exact question order, option_order, and selected_option_ids
--   - serialize_attempt_payload omits correct_option_ids and explanation.

-- ---------------------------------------------------------------------------
-- 3. Replace check_answer(question_id, option_id) with attempt-bound signature
-- ---------------------------------------------------------------------------

drop function if exists public.check_answer(uuid, uuid);

-- RPC: check_answer
-- Caller: active attempt owner whose attempt is currently in_progress.
-- Why: validates attempt ownership, in_progress state, question/option membership in the
--      attempt, and reveal rules (open quiz OR ended live quiz, AND question is not in
--      any unended published live quiz), then returns correctness + explanation without
--      mutating attempt state (saving goes through save_answer).
create or replace function public.check_answer(
    attempt_id uuid,
    question_id uuid,
    option_id uuid
)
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
    v_attempt public.quiz_attempts;
    v_quiz public.quizzes;
    v_aq public.quiz_attempt_questions;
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

    if attempt_id is null or question_id is null or option_id is null then
        raise exception 'attempt_id, question_id, and option_id are required'
            using errcode = '22023';
    end if;

    select a.* into v_attempt
    from public.quiz_attempts a
    where a.id = attempt_id;

    if not found then
        raise exception 'Attempt not found'
            using errcode = 'P0002';
    end if;

    if v_attempt.user_id <> v_caller_id then
        raise exception 'Only the attempt owner can check answers'
            using errcode = '42501';
    end if;

    if v_attempt.status <> 'in_progress' then
        raise exception 'Attempt is not in progress'
            using errcode = '22023';
    end if;

    select aq.* into v_aq
    from public.quiz_attempt_questions aq
    where aq.attempt_id = attempt_id
      and aq.question_id = question_id;

    if not found then
        raise exception 'Question does not belong to this attempt'
            using errcode = 'P0002';
    end if;

    if not (option_id = any(v_aq.option_order)) then
        raise exception 'Option does not belong to this question'
            using errcode = '22023';
    end if;

    select qz.* into v_quiz
    from public.quizzes qz
    where qz.id = v_attempt.quiz_id;

    if v_quiz.kind = 'live' and v_now <= v_quiz.ends_at then
        raise exception 'Answers are not available until the live quiz ends'
            using errcode = '42501';
    end if;

    -- Cross-quiz safety check: deny if this question belongs to ANY unended published live quiz,
    -- even when the current attempt is for an open quiz.
    if exists (
        select 1
        from public.quiz_quiz_questions qq
        join public.quizzes qz on qz.id = qq.quiz_id
        where qq.question_id = check_answer.question_id
          and qz.kind = 'live'
          and qz.status = 'published'
          and qz.ends_at > v_now
    ) then
        raise exception 'Answers are not available until the live quiz ends'
            using errcode = '42501';
    end if;

    select ak.* into v_ak
    from public.quiz_answer_keys ak
    where ak.question_id = check_answer.question_id;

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

-- ---------------------------------------------------------------------------
-- 4. get_attempt_review(attempt_id)
-- ---------------------------------------------------------------------------

-- RPC: get_attempt_review
-- Caller: active attempt owner only, after attempt is finalized and answers are unlocked.
-- Why: returns per-question review in saved attempt order with selected options, correct
--      options, explanation, and is_correct. Reads question/option tables directly as
--      security definer (no removed=false filter) so removed questions still render in old reviews.
create or replace function public.get_attempt_review(attempt_id uuid)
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
    v_attempt public.quiz_attempts;
    v_quiz public.quizzes;
    v_subject_name text;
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

    if attempt_id is null then
        raise exception 'attempt_id is required'
            using errcode = '22023';
    end if;

    select a.* into v_attempt
    from public.quiz_attempts a
    where a.id = attempt_id;

    if not found then
        raise exception 'Attempt not found'
            using errcode = 'P0002';
    end if;

    if v_attempt.user_id <> v_caller_id then
        raise exception 'Only the attempt owner can review this attempt'
            using errcode = '42501';
    end if;

    if v_attempt.status not in ('submitted', 'auto_submitted', 'forfeited') then
        raise exception 'Attempt review is only available after submission'
            using errcode = '22023';
    end if;

    select qz.* into v_quiz
    from public.quizzes qz
    where qz.id = v_attempt.quiz_id;

    select s.name into v_subject_name
    from public.subjects s
    where s.id = v_quiz.subject_id;

    if not (v_quiz.kind = 'open' or v_now > v_quiz.ends_at) then
        raise exception 'Answers are not available until the live quiz ends'
            using errcode = '42501';
    end if;

    return jsonb_build_object(
        'attempt', jsonb_build_object(
            'id', v_attempt.id,
            'quiz_id', v_attempt.quiz_id,
            'quiz_title', v_quiz.title,
            'subject_name', coalesce(v_subject_name, ''),
            'status', v_attempt.status,
            'score', coalesce(v_attempt.score, 0),
            'total', v_attempt.total,
            'time_taken_sec', v_attempt.time_taken_sec,
            'started_at', v_attempt.started_at,
            'submitted_at', v_attempt.submitted_at,
            'is_replay', v_attempt.is_replay
        ),
        'questions', coalesce((
            select jsonb_agg(
                jsonb_build_object(
                    'question_id', aq.question_id,
                    'position', aq.position,
                    'body', q.body,
                    'image_url', q.image_url,
                    'removed', q.removed,
                    'options', coalesce((
                        select jsonb_agg(
                            jsonb_build_object(
                                'id', o.id,
                                'body', o.body,
                                'image_url', o.image_url
                            )
                            order by array_position(aq.option_order, o.id)
                        )
                        from public.quiz_options o
                        where o.id = any(aq.option_order)
                    ), '[]'::jsonb),
                    'selected_option_ids', aq.selected_option_ids,
                    'correct_option_ids', ak.correct_option_ids,
                    'explanation', ak.explanation,
                    'is_correct', coalesce(aq.is_correct, false)
                )
                order by aq.position asc
            )
            from public.quiz_attempt_questions aq
            join public.quiz_questions q on q.id = aq.question_id
            join public.quiz_answer_keys ak on ak.question_id = aq.question_id
            where aq.attempt_id = v_attempt.id
        ), '[]'::jsonb)
    );
end;
$$;

-- ---------------------------------------------------------------------------
-- 5. list_my_attempts(quiz_id default null)
-- ---------------------------------------------------------------------------

-- RPC: list_my_attempts
-- Caller: active signed-in user (own attempts only).
-- Why: returns attempt history as JSONB array ordered newest first, including archived quizzes/subjects.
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
                'can_review', t.can_review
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
                    and (qz.kind = 'open' or v_now > qz.ends_at)
                ) as can_review
            from public.quiz_attempts a
            join public.quizzes qz on qz.id = a.quiz_id
            join public.subjects s on s.id = qz.subject_id
            where a.user_id = v_caller_id
              and (list_my_attempts.quiz_id is null or a.quiz_id = list_my_attempts.quiz_id)
        ) t
    ), '[]'::jsonb);
end;
$$;

-- ---------------------------------------------------------------------------
-- 6. Explicit least-privilege function grants
-- ---------------------------------------------------------------------------

revoke all on function public.check_answer(uuid, uuid, uuid) from public, anon;
revoke all on function public.get_attempt_review(uuid) from public, anon;
revoke all on function public.list_my_attempts(uuid) from public, anon;

grant execute on function public.check_answer(uuid, uuid, uuid) to authenticated;
grant execute on function public.get_attempt_review(uuid) to authenticated;
grant execute on function public.list_my_attempts(uuid) to authenticated;
