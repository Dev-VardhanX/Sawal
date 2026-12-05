-- Migration: 20261206000006_attempt_functions.sql
-- Concern: Attempt lifecycle RPC functions (start_attempt with resume, save_answer,
--          log_violation, submit_attempt) and shared server-side grading helper.

-- Helper: grades all questions of an attempt against quiz_answer_keys and finalizes quiz_attempts.
-- Caller: private helper used by submit_attempt, log_violation, and start_attempt (expired resume).
-- Why: keeps all grading logic strictly server-side and in one single code path.
create or replace function private.grade_and_finalize_attempt(
    p_attempt_id uuid,
    p_status public.attempt_status,
    p_submitted_at timestamptz
)
returns public.quiz_attempts
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_attempt public.quiz_attempts;
    v_score integer := 0;
    v_total integer := 0;
    v_time_taken integer;
begin
    if p_status not in ('submitted', 'auto_submitted', 'forfeited') then
        raise exception 'Invalid final attempt status: %', p_status
            using errcode = '22023';
    end if;

    select a.* into v_attempt
    from public.quiz_attempts a
    where a.id = p_attempt_id
    for update;

    if not found then
        raise exception 'Attempt not found'
            using errcode = 'P0002';
    end if;

    -- Grade each attempt question: exact set match between selected_option_ids
    -- and quiz_answer_keys.correct_option_ids (1 point per correct answer, no negative marking).
    update public.quiz_attempt_questions aq
    set is_correct = (
        cardinality(aq.selected_option_ids) > 0
        and cardinality(aq.selected_option_ids) = cardinality(ak.correct_option_ids)
        and aq.selected_option_ids <@ ak.correct_option_ids
        and ak.correct_option_ids <@ aq.selected_option_ids
    )
    from public.quiz_answer_keys ak
    where aq.attempt_id = p_attempt_id
      and ak.question_id = aq.question_id;

    select
        count(*) filter (where aq.is_correct = true)::integer,
        count(*)::integer
    into v_score, v_total
    from public.quiz_attempt_questions aq
    where aq.attempt_id = p_attempt_id;

    v_time_taken := greatest(
        0,
        floor(extract(epoch from (p_submitted_at - v_attempt.started_at)))::integer
    );

    update public.quiz_attempts a
    set
        score = v_score,
        total = v_total,
        time_taken_sec = v_time_taken,
        submitted_at = p_submitted_at,
        status = p_status
    where a.id = p_attempt_id
    returning a.* into v_attempt;

    return v_attempt;
end;
$$;

-- Helper: serializes an attempt and its ordered questions/options WITHOUT answer keys.
-- Caller: private helper used by start_attempt only.
-- Why: guarantees fresh starts and resumed attempts return the exact same structure
--      with saved option_order and selected_option_ids, and never leak answers.
create or replace function private.serialize_attempt_payload(p_attempt_id uuid)
returns jsonb
language sql
security definer
stable
set search_path = ''
as $$
    select jsonb_build_object(
        'attempt', jsonb_build_object(
            'id', a.id,
            'quiz_id', a.quiz_id,
            'started_at', a.started_at,
            'status', a.status,
            'is_replay', a.is_replay,
            'counts_for_leaderboard', a.counts_for_leaderboard,
            'violations', a.violations,
            'total', a.total,
            'total_time_sec', case when qz.kind = 'live' and not a.is_replay then qz.total_time_sec else null end,
            'ends_at', case when qz.kind = 'live' and not a.is_replay then qz.ends_at else null end
        ),
        'questions', coalesce((
            select jsonb_agg(
                jsonb_build_object(
                    'question_id', aq.question_id,
                    'position', aq.position,
                    'body', q.body,
                    'image_url', q.image_url,
                    'type', q.type,
                    'time_limit_sec', case
                        when qz.kind = 'live' and not a.is_replay
                            then coalesce(q.time_limit_sec, qz.default_time_per_question_sec)
                        else null
                    end,
                    'shown_at', aq.shown_at,
                    'selected_option_ids', aq.selected_option_ids,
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
                    ), '[]'::jsonb)
                )
                order by aq.position asc
            )
            from public.quiz_attempt_questions aq
            join public.quiz_questions q on q.id = aq.question_id
            where aq.attempt_id = a.id
        ), '[]'::jsonb)
    )
    from public.quiz_attempts a
    join public.quizzes qz on qz.id = a.quiz_id
    where a.id = p_attempt_id;
$$;

revoke all on function private.grade_and_finalize_attempt(uuid, public.attempt_status, timestamptz) from public, anon, authenticated;
revoke all on function private.serialize_attempt_payload(uuid) from public, anon, authenticated;

-- RPC: start_attempt
-- Caller: any active user (student, faculty, or admin).
-- Why: resumes an in_progress attempt if still within time, or starts a new
--      attempt enforcing live window/grace-period/replay and open max_attempts rules,
--      saving question and option order on quiz_attempt_questions without answer keys.
create or replace function public.start_attempt(quiz_id uuid)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
#variable_conflict use_variable
declare
    v_caller_id uuid := auth.uid();
    v_caller public.profiles;
    v_quiz public.quizzes;
    v_existing public.quiz_attempts;
    v_now timestamptz := now();
    v_deadline timestamptz;
    v_is_replay boolean := false;
    v_counts_for_leaderboard boolean := false;
    v_attempt_count integer;
    v_question_count integer;
    v_attempt_id uuid;
    v_rec record;
    v_pos integer := 0;
    v_option_order uuid[];
begin
    if v_caller_id is null then
        raise exception 'Authentication required'
            using errcode = '42501';
    end if;

    select p.* into v_caller
    from public.profiles p
    where p.id = v_caller_id;

    if not found or v_caller.status <> 'active' then
        raise exception 'Active account required to start a quiz'
            using errcode = '42501';
    end if;

    if quiz_id is null then
        raise exception 'quiz_id is required'
            using errcode = '22023';
    end if;

    -- Prevent concurrent start_attempt races for the same user and quiz.
    perform pg_advisory_xact_lock(hashtext(v_caller_id::text || ':' || quiz_id::text));

    select qz.* into v_quiz
    from public.quizzes qz
    where qz.id = quiz_id;

    if not found then
        raise exception 'Quiz not found'
            using errcode = 'P0002';
    end if;

    if v_quiz.status <> 'published' then
        raise exception 'Quiz is not published'
            using errcode = '42501';
    end if;

    -- Check for an existing in_progress attempt to resume.
    select a.* into v_existing
    from public.quiz_attempts a
    where a.quiz_id = quiz_id
      and a.user_id = v_caller_id
      and a.status = 'in_progress'
    for update;

    if found then
        if v_quiz.kind = 'live' and not v_existing.is_replay then
            v_deadline := least(
                v_existing.started_at + make_interval(secs => v_quiz.total_time_sec),
                v_quiz.ends_at
            ) + interval '30 seconds';

            if v_now <= v_deadline then
                return private.serialize_attempt_payload(v_existing.id);
            else
                -- Expired live attempt: auto-finalize it so replay can start after ends_at.
                perform private.grade_and_finalize_attempt(
                    v_existing.id,
                    'auto_submitted'::public.attempt_status,
                    least(
                        v_existing.started_at + make_interval(secs => v_quiz.total_time_sec),
                        v_quiz.ends_at
                    )
                );
            end if;
        else
            -- Open quiz or replay attempt has no timer: always resume.
            return private.serialize_attempt_payload(v_existing.id);
        end if;
    end if;

    -- Determine eligibility and flags for a new attempt.
    if v_quiz.kind = 'live' then
        if v_now < v_quiz.starts_at then
            raise exception 'Live quiz has not started yet'
                using errcode = '22023';
        end if;

        if v_now <= v_quiz.ends_at then
            if exists (
                select 1
                from public.quiz_attempts a
                where a.quiz_id = quiz_id
                  and a.user_id = v_caller_id
                  and a.is_replay = false
            ) then
                raise exception 'You have already attempted this live quiz'
                    using errcode = '23505';
            end if;

            v_is_replay := false;
            v_counts_for_leaderboard := (
                v_now <= v_quiz.starts_at + make_interval(mins => v_quiz.grace_minutes)
            );
        else
            v_is_replay := true;
            v_counts_for_leaderboard := false;
        end if;
    else
        -- Open quiz: untimed, unlimited unless max_attempts is configured, never ranked.
        if v_quiz.max_attempts is not null then
            select count(*)::integer into v_attempt_count
            from public.quiz_attempts a
            where a.quiz_id = quiz_id
              and a.user_id = v_caller_id;

            if v_attempt_count >= v_quiz.max_attempts then
                raise exception 'Maximum attempts reached for this quiz'
                    using errcode = '22023';
            end if;
        end if;

        v_is_replay := false;
        v_counts_for_leaderboard := false;
    end if;

    select count(*)::integer into v_question_count
    from public.quiz_quiz_questions qq
    join public.quiz_questions q on q.id = qq.question_id
    where qq.quiz_id = quiz_id
      and q.removed = false;

    if v_question_count = 0 then
        raise exception 'Quiz has no active questions'
            using errcode = '22023';
    end if;

    insert into public.quiz_attempts (
        quiz_id,
        user_id,
        started_at,
        total,
        counts_for_leaderboard,
        is_replay,
        status
    )
    values (
        quiz_id,
        v_caller_id,
        v_now,
        v_question_count,
        v_counts_for_leaderboard,
        v_is_replay,
        'in_progress'
    )
    returning id into v_attempt_id;

    for v_rec in
        select q.id as question_id, q.lock_option_order
        from public.quiz_quiz_questions qq
        join public.quiz_questions q on q.id = qq.question_id
        where qq.quiz_id = quiz_id
          and q.removed = false
        order by
            case when v_quiz.shuffle_questions then random() else 0 end,
            qq.position asc
    loop
        select array_agg(
            o.id
            order by
                case when v_quiz.shuffle_options and not v_rec.lock_option_order then random() else 0 end,
                o.position asc
        )
        into v_option_order
        from public.quiz_options o
        where o.question_id = v_rec.question_id;

        if v_option_order is null or cardinality(v_option_order) < 2 then
            raise exception 'Question % has fewer than 2 options', v_rec.question_id
                using errcode = '22023';
        end if;

        insert into public.quiz_attempt_questions (
            attempt_id,
            question_id,
            position,
            option_order,
            shown_at
        )
        values (
            v_attempt_id,
            v_rec.question_id,
            v_pos,
            v_option_order,
            case when v_pos = 0 then v_now else null end
        );

        v_pos := v_pos + 1;
    end loop;

    return private.serialize_attempt_payload(v_attempt_id);
end;
$$;

-- RPC: save_answer
-- Caller: attempt owner (active user).
-- Why: saves selected option IDs for one question while enforcing ownership,
--      option membership, single-answer cardinality, and server-clock time limits.
create or replace function public.save_answer(
    attempt_id uuid,
    question_id uuid,
    selected_option_ids uuid[]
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
    v_attempt public.quiz_attempts;
    v_quiz public.quizzes;
    v_aq public.quiz_attempt_questions;
    v_q public.quiz_questions;
    v_now timestamptz := now();
    v_selected uuid[];
    v_deadline timestamptz;
    v_q_limit integer;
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

    if attempt_id is null or question_id is null then
        raise exception 'attempt_id and question_id are required'
            using errcode = '22023';
    end if;

    select a.* into v_attempt
    from public.quiz_attempts a
    where a.id = attempt_id
    for update;

    if not found then
        raise exception 'Attempt not found'
            using errcode = 'P0002';
    end if;

    if v_attempt.user_id <> v_caller_id then
        raise exception 'Only the attempt owner can save answers'
            using errcode = '42501';
    end if;

    if v_attempt.status <> 'in_progress' then
        raise exception 'Cannot save answers on a finalized attempt'
            using errcode = '22023';
    end if;

    select qz.* into v_quiz
    from public.quizzes qz
    where qz.id = v_attempt.quiz_id;

    select aq.* into v_aq
    from public.quiz_attempt_questions aq
    where aq.attempt_id = attempt_id
      and aq.question_id = question_id
    for update;

    if not found then
        raise exception 'Question does not belong to this attempt'
            using errcode = 'P0002';
    end if;

    select q.* into v_q
    from public.quiz_questions q
    where q.id = question_id;

    -- Deduplicate selected_option_ids and verify every ID belongs to this question's options.
    select coalesce(array_agg(distinct x), '{}')
    into v_selected
    from unnest(coalesce(selected_option_ids, '{}')) as x
    where x is not null;

    if exists (
        select 1
        from unnest(v_selected) as s(opt_id)
        where not (s.opt_id = any(v_aq.option_order))
    ) then
        raise exception 'Selected option does not belong to this question'
            using errcode = '22023';
    end if;

    if v_q.type in ('single', 'truefalse') and cardinality(v_selected) > 1 then
        raise exception 'Single-answer questions accept at most one option'
            using errcode = '22023';
    end if;

    -- Enforce server-clock timers for live non-replay attempts.
    if v_quiz.kind = 'live' and not v_attempt.is_replay then
        v_deadline := least(
            v_attempt.started_at + make_interval(secs => v_quiz.total_time_sec),
            v_quiz.ends_at
        ) + interval '30 seconds';

        if v_now > v_deadline then
            raise exception 'Total quiz time limit exceeded'
                using errcode = '22023';
        end if;

        v_q_limit := coalesce(v_q.time_limit_sec, v_quiz.default_time_per_question_sec);
        if v_q_limit is not null and v_aq.shown_at is not null then
            if v_now > v_aq.shown_at + make_interval(secs => v_q_limit) then
                raise exception 'Per-question time limit exceeded'
                    using errcode = '22023';
            end if;
        end if;
    end if;

    update public.quiz_attempt_questions aq
    set
        selected_option_ids = v_selected,
        shown_at = coalesce(aq.shown_at, v_now)
    where aq.attempt_id = attempt_id
      and aq.question_id = question_id;

    -- Mark the next question as shown when advancing.
    update public.quiz_attempt_questions aq
    set shown_at = coalesce(aq.shown_at, v_now)
    where aq.attempt_id = attempt_id
      and aq.position = v_aq.position + 1;

    return jsonb_build_object(
        'attempt_id', attempt_id,
        'question_id', question_id,
        'selected_option_ids', v_selected,
        'saved', true
    );
end;
$$;

-- RPC: log_violation
-- Caller: attempt owner (active user).
-- Why: increments violations by 1 and auto-submits + grades the attempt
--      when max_violations is reached.
create or replace function public.log_violation(attempt_id uuid)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
#variable_conflict use_variable
declare
    v_caller_id uuid := auth.uid();
    v_caller public.profiles;
    v_attempt public.quiz_attempts;
    v_quiz public.quizzes;
    v_now timestamptz := now();
    v_auto_submitted boolean := false;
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
    where a.id = attempt_id
    for update;

    if not found then
        raise exception 'Attempt not found'
            using errcode = 'P0002';
    end if;

    if v_attempt.user_id <> v_caller_id then
        raise exception 'Only the attempt owner can log violations'
            using errcode = '42501';
    end if;

    if v_attempt.status <> 'in_progress' then
        raise exception 'Cannot log violation on a finalized attempt'
            using errcode = '22023';
    end if;

    select qz.* into v_quiz
    from public.quizzes qz
    where qz.id = v_attempt.quiz_id;

    update public.quiz_attempts a
    set violations = a.violations + 1
    where a.id = attempt_id
    returning a.* into v_attempt;

    if v_quiz.max_violations is not null
       and not v_attempt.is_replay
       and v_attempt.violations >= v_quiz.max_violations then
        v_attempt := private.grade_and_finalize_attempt(
            attempt_id,
            'auto_submitted'::public.attempt_status,
            v_now
        );
        v_auto_submitted := true;
    end if;

    return jsonb_build_object(
        'attempt_id', v_attempt.id,
        'violations', v_attempt.violations,
        'auto_submitted', v_auto_submitted,
        'status', v_attempt.status
    );
end;
$$;

-- RPC: submit_attempt
-- Caller: attempt owner (active user).
-- Why: enforces server-side time limits (total_time_sec + 30s grace for live attempts),
--      grades answers against quiz_answer_keys, and stores score/time/status.
create or replace function public.submit_attempt(
    attempt_id uuid,
    forfeit boolean default false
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
    v_attempt public.quiz_attempts;
    v_quiz public.quizzes;
    v_now timestamptz := now();
    v_deadline timestamptz;
    v_final_status public.attempt_status;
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
    where a.id = attempt_id
    for update;

    if not found then
        raise exception 'Attempt not found'
            using errcode = 'P0002';
    end if;

    if v_attempt.user_id <> v_caller_id then
        raise exception 'Only the attempt owner can submit this attempt'
            using errcode = '42501';
    end if;

    if v_attempt.status <> 'in_progress' then
        raise exception 'Attempt has already been submitted'
            using errcode = '22023';
    end if;

    select qz.* into v_quiz
    from public.quizzes qz
    where qz.id = v_attempt.quiz_id;

    if v_quiz.kind = 'live' and not v_attempt.is_replay then
        v_deadline := least(
            v_attempt.started_at + make_interval(secs => v_quiz.total_time_sec),
            v_quiz.ends_at
        ) + interval '30 seconds';

        if v_now > v_deadline then
            raise exception 'Submission rejected: time limit exceeded'
                using errcode = '22023';
        end if;
    end if;

    v_final_status := case
        when coalesce(forfeit, false) then 'forfeited'::public.attempt_status
        else 'submitted'::public.attempt_status
    end;

    v_attempt := private.grade_and_finalize_attempt(attempt_id, v_final_status, v_now);

    return jsonb_build_object(
        'attempt_id', v_attempt.id,
        'quiz_id', v_attempt.quiz_id,
        'score', v_attempt.score,
        'total', v_attempt.total,
        'time_taken_sec', v_attempt.time_taken_sec,
        'submitted_at', v_attempt.submitted_at,
        'status', v_attempt.status,
        'counts_for_leaderboard', v_attempt.counts_for_leaderboard,
        'is_replay', v_attempt.is_replay
    );
end;
$$;

revoke all on function public.start_attempt(uuid) from public, anon;
revoke all on function public.save_answer(uuid, uuid, uuid[]) from public, anon;
revoke all on function public.log_violation(uuid) from public, anon;
revoke all on function public.submit_attempt(uuid, boolean) from public, anon;

grant execute on function public.start_attempt(uuid) to authenticated;
grant execute on function public.save_answer(uuid, uuid, uuid[]) to authenticated;
grant execute on function public.log_violation(uuid) to authenticated;
grant execute on function public.submit_attempt(uuid, boolean) to authenticated;
