-- Migration: 20261206000014_live_quizzes.sql
-- Concern: Server-side live quizzes (create/update/status/delete locks, get_server_time,
--          start_attempt hard-stop deadline & payload, forward-only show_question,
--          per-question + deadline save_answer, idempotent log_violation + last_violation_at,
--          submit_attempt grace, ends_at + 30s answer unlock, top-50 + caller leaderboard).

-- ---------------------------------------------------------------------------
-- 1. Schema updates: live constraints on quizzes & tracking columns on quiz_attempts
-- ---------------------------------------------------------------------------

-- Allow live quizzes with per-question-only timing (total_time_sec null) while
-- enforcing hard-stop window length, max_violations in 1..10, and grace_minutes in 0..30.
alter table public.quizzes
    drop constraint if exists quizzes_live_schedule_chk,
    add constraint quizzes_live_schedule_chk check (
        (
            kind = 'open'
            and starts_at is null
            and ends_at is null
            and default_time_per_question_sec is null
            and total_time_sec is null
            and max_violations is null
        )
        or (
            kind = 'live'
            and starts_at is not null
            and ends_at is not null
            and ends_at > starts_at
            and (
                total_time_sec is null
                or total_time_sec <= extract(epoch from (ends_at - starts_at))
            )
            and (max_violations is null or max_violations between 1 and 10)
            and grace_minutes between 0 and 30
        )
    );

alter table public.quiz_attempts
    add column if not exists current_position integer not null default 0
        check (current_position >= 0),
    add column if not exists last_violation_at timestamptz;

-- ---------------------------------------------------------------------------
-- 2. Private helpers: deadline calculation, summary serialization, live validation
-- ---------------------------------------------------------------------------

-- Helper: computes the hard-stop attempt deadline for an active live non-replay attempt.
-- Caller: private helpers and attempt RPCs only; revoked from API roles.
-- Why: centralizes least(started_at + total_time_sec, ends_at) and handles null total_time_sec.
create or replace function private.compute_live_attempt_deadline(
    p_started_at timestamptz,
    p_total_time_sec integer,
    p_ends_at timestamptz
)
returns timestamptz
language sql
immutable
set search_path = ''
as $$
    select case
        when p_total_time_sec is not null
            then least(p_started_at + make_interval(secs => p_total_time_sec), p_ends_at)
        else p_ends_at
    end;
$$;

-- Helper: validates live quiz scheduling, timing rule, violation cap, and grace window.
-- Caller: private helper used by create_quiz, update_quiz, and set_quiz_status only.
-- Why: ensures every live quiz has valid future/window bounds and at least one timer covering questions.
create or replace function private.validate_live_quiz_config(
    p_starts_at timestamptz,
    p_ends_at timestamptz,
    p_total_time_sec integer,
    p_default_time_per_question_sec integer,
    p_max_violations integer,
    p_grace_minutes integer,
    p_question_ids uuid[],
    p_require_future_start boolean,
    p_now timestamptz
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_window_sec double precision;
    v_untimed_count integer;
begin
    if p_starts_at is null or p_ends_at is null then
        raise exception 'Live quizzes require starts_at and ends_at'
            using errcode = '22023';
    end if;

    if p_ends_at <= p_starts_at then
        raise exception 'ends_at must be after starts_at'
            using errcode = '22023';
    end if;

    if p_require_future_start and p_starts_at <= p_now then
        raise exception 'starts_at must be in the future'
            using errcode = '22023';
    end if;

    if p_total_time_sec is not null then
        if p_total_time_sec not between 10 and 14400 then
            raise exception 'total_time_sec must be between 10 and 14400 seconds'
                using errcode = '22023';
        end if;

        v_window_sec := extract(epoch from (p_ends_at - p_starts_at));
        if p_total_time_sec > v_window_sec then
            raise exception 'total_time_sec cannot exceed the quiz window length'
                using errcode = '22023';
        end if;
    end if;

    if p_default_time_per_question_sec is not null
       and p_default_time_per_question_sec not between 5 and 3600 then
        raise exception 'default_time_per_question_sec must be between 5 and 3600 seconds'
            using errcode = '22023';
    end if;

    if p_max_violations not between 1 and 10 then
        raise exception 'max_violations must be between 1 and 10'
            using errcode = '22023';
    end if;

    if p_grace_minutes not between 0 and 30 then
        raise exception 'grace_minutes must be between 0 and 30'
            using errcode = '22023';
    end if;

    -- Must have total_time_sec and/or default_time_per_question_sec and/or every question timed.
    if p_total_time_sec is null and p_default_time_per_question_sec is null then
        select count(*)::integer into v_untimed_count
        from public.quiz_questions q
        where q.id = any(p_question_ids)
          and q.removed = false
          and q.time_limit_sec is null;

        if coalesce(cardinality(p_question_ids), 0) = 0 or v_untimed_count > 0 then
            raise exception 'Live quizzes require total_time_sec or per-question timing on every question'
                using errcode = '22023';
        end if;
    end if;
end;
$$;

-- Helper: serializes a quiz summary (including live schedule/timing settings) and question IDs.
-- Caller: private helper used by create_quiz, update_quiz, and set_quiz_status only.
-- Why: returns complete quiz metadata without exposing question stems or answer keys.
create or replace function private.serialize_quiz_summary(p_quiz_id uuid)
returns jsonb
language sql
security definer
stable
set search_path = ''
as $$
    select jsonb_build_object(
        'id', qz.id,
        'title', qz.title,
        'subject_id', qz.subject_id,
        'unit_id', qz.unit_id,
        'kind', qz.kind,
        'shuffle_questions', qz.shuffle_questions,
        'shuffle_options', qz.shuffle_options,
        'max_attempts', qz.max_attempts,
        'starts_at', qz.starts_at,
        'ends_at', qz.ends_at,
        'total_time_sec', qz.total_time_sec,
        'default_time_per_question_sec', qz.default_time_per_question_sec,
        'max_violations', qz.max_violations,
        'grace_minutes', qz.grace_minutes,
        'leaderboard_visibility', qz.leaderboard_visibility,
        'status', qz.status,
        'created_by', qz.created_by,
        'updated_at', qz.updated_at,
        'question_ids', coalesce((
            select jsonb_agg(qq.question_id order by qq.position asc)
            from public.quiz_quiz_questions qq
            where qq.quiz_id = qz.id
        ), '[]'::jsonb),
        'question_count', (
            select count(*)::integer
            from public.quiz_quiz_questions qq
            where qq.quiz_id = qz.id
        ),
        'has_attempts', exists (
            select 1
            from public.quiz_attempts a
            where a.quiz_id = qz.id
        )
    )
    from public.quizzes qz
    where qz.id = p_quiz_id;
$$;

revoke all on function private.compute_live_attempt_deadline(timestamptz, integer, timestamptz) from public, anon, authenticated;
revoke all on function private.validate_live_quiz_config(timestamptz, timestamptz, integer, integer, integer, integer, uuid[], boolean, timestamptz) from public, anon, authenticated;
revoke all on function private.serialize_quiz_summary(uuid) from public, anon, authenticated;

-- ---------------------------------------------------------------------------
-- 3. Quiz builder RPCs: create_quiz, update_quiz, set_quiz_status, delete_quiz
-- ---------------------------------------------------------------------------

-- Replace old signatures cleanly without leaving overloads.
drop function if exists public.create_quiz(text, uuid, uuid, boolean, boolean, integer, uuid[]);
drop function if exists public.update_quiz(uuid, text, uuid, uuid, boolean, boolean, integer, uuid[]);

-- RPC: create_quiz
-- Caller: active faculty or active admin only.
-- Why: atomically creates an open or live draft quiz with ordered quiz_quiz_questions,
--      validating all scheduling/timing/violation/grace rules on the server.
create or replace function public.create_quiz(
    title text,
    subject_id uuid,
    unit_id uuid,
    shuffle_questions boolean,
    shuffle_options boolean,
    max_attempts integer,
    question_ids uuid[],
    kind public.quiz_kind default 'open',
    starts_at timestamptz default null,
    ends_at timestamptz default null,
    total_time_sec integer default null,
    default_time_per_question_sec integer default null,
    max_violations integer default null,
    grace_minutes integer default null,
    leaderboard_visibility public.leaderboard_visibility default null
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
    v_now timestamptz := now();
    v_norm_title text;
    v_subject_archived boolean;
    v_kind public.quiz_kind := coalesce(kind, 'open'::public.quiz_kind);
    v_max_violations integer;
    v_grace_minutes integer;
    v_visibility public.leaderboard_visibility;
    v_quiz_id uuid;
begin
    if v_caller_id is null then
        raise exception 'Authentication required'
            using errcode = '42501';
    end if;

    select p.* into v_caller
    from public.profiles p
    where p.id = v_caller_id;

    if not found or v_caller.status <> 'active' or v_caller.role not in ('faculty', 'admin') then
        raise exception 'Only active faculty or admins can create quizzes'
            using errcode = '42501';
    end if;

    v_norm_title := private.validate_quiz_inputs(
        title, subject_id, unit_id, max_attempts, question_ids
    );

    select s.archived into v_subject_archived
    from public.subjects s
    where s.id = subject_id;

    if v_subject_archived then
        raise exception 'Cannot create a quiz in an archived subject'
            using errcode = '22023';
    end if;

    if v_kind = 'open' then
        if starts_at is not null
           or ends_at is not null
           or total_time_sec is not null
           or default_time_per_question_sec is not null
           or max_violations is not null
           or grace_minutes is not null
           or leaderboard_visibility is not null then
            raise exception 'Open quizzes cannot set live scheduling or timer fields'
                using errcode = '22023';
        end if;
        v_max_violations := null;
        v_grace_minutes := 5;
        v_visibility := 'names'::public.leaderboard_visibility;
    else
        if max_attempts is not null then
            raise exception 'Live quizzes do not use max_attempts'
                using errcode = '22023';
        end if;

        v_max_violations := coalesce(max_violations, 3);
        v_grace_minutes := coalesce(grace_minutes, 5);
        v_visibility := coalesce(leaderboard_visibility, 'names'::public.leaderboard_visibility);

        perform private.validate_live_quiz_config(
            starts_at,
            ends_at,
            total_time_sec,
            default_time_per_question_sec,
            v_max_violations,
            v_grace_minutes,
            question_ids,
            true,
            v_now
        );
    end if;

    insert into public.quizzes (
        title,
        subject_id,
        unit_id,
        kind,
        default_time_per_question_sec,
        total_time_sec,
        shuffle_questions,
        shuffle_options,
        max_violations,
        max_attempts,
        starts_at,
        ends_at,
        grace_minutes,
        leaderboard_visibility,
        status,
        created_by
    )
    values (
        v_norm_title,
        subject_id,
        unit_id,
        v_kind,
        case when v_kind = 'live' then default_time_per_question_sec else null end,
        case when v_kind = 'live' then total_time_sec else null end,
        coalesce(shuffle_questions, false),
        coalesce(shuffle_options, false),
        v_max_violations,
        case when v_kind = 'open' then max_attempts else null end,
        case when v_kind = 'live' then starts_at else null end,
        case when v_kind = 'live' then ends_at else null end,
        v_grace_minutes,
        v_visibility,
        'draft',
        v_caller_id
    )
    returning id into v_quiz_id;

    insert into public.quiz_quiz_questions (quiz_id, question_id, position)
    select v_quiz_id, t.qid, (t.pos - 1)::integer
    from unnest(question_ids) with ordinality as t(qid, pos);

    return private.serialize_quiz_summary(v_quiz_id);
end;
$$;

-- RPC: update_quiz
-- Caller: active admin (any quiz) or active faculty (own quiz only).
-- Why: updates open or live quiz settings atomically. Once attempts exist (or once starts_at
--      is reached for live quizzes), question set and live schedule/timing lock; title and
--      leaderboard_visibility remain editable.
create or replace function public.update_quiz(
    quiz_id uuid,
    title text,
    subject_id uuid,
    unit_id uuid,
    shuffle_questions boolean,
    shuffle_options boolean,
    max_attempts integer,
    question_ids uuid[],
    kind public.quiz_kind default null,
    starts_at timestamptz default null,
    ends_at timestamptz default null,
    total_time_sec integer default null,
    default_time_per_question_sec integer default null,
    max_violations integer default null,
    grace_minutes integer default null,
    leaderboard_visibility public.leaderboard_visibility default null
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
    v_quiz public.quizzes;
    v_now timestamptz := now();
    v_norm_title text;
    v_has_attempts boolean;
    v_existing_qids uuid[];
    v_live_locked boolean := false;
    v_qset_locked boolean := false;
    v_eff_starts_at timestamptz;
    v_eff_ends_at timestamptz;
    v_eff_total_time integer;
    v_eff_default_q_time integer;
    v_eff_max_violations integer;
    v_eff_grace_minutes integer;
    v_eff_visibility public.leaderboard_visibility;
begin
    if v_caller_id is null then
        raise exception 'Authentication required'
            using errcode = '42501';
    end if;

    select p.* into v_caller
    from public.profiles p
    where p.id = v_caller_id;

    if not found or v_caller.status <> 'active' or v_caller.role not in ('faculty', 'admin') then
        raise exception 'Only active faculty or admins can update quizzes'
            using errcode = '42501';
    end if;

    if quiz_id is null then
        raise exception 'quiz_id is required'
            using errcode = '22023';
    end if;

    select qz.* into v_quiz
    from public.quizzes qz
    where qz.id = quiz_id
    for update;

    if not found then
        raise exception 'Quiz not found'
            using errcode = 'P0002';
    end if;

    if v_caller.role = 'faculty' and v_quiz.created_by <> v_caller_id then
        raise exception 'Faculty can only edit their own quizzes'
            using errcode = '42501';
    end if;

    if kind is not null and kind <> v_quiz.kind then
        raise exception 'Cannot change the kind of an existing quiz'
            using errcode = '22023';
    end if;

    if subject_id is null or subject_id <> v_quiz.subject_id then
        raise exception 'Cannot change the subject of an existing quiz'
            using errcode = '22023';
    end if;

    select exists (
        select 1 from public.quiz_attempts a where a.quiz_id = update_quiz.quiz_id
    ) into v_has_attempts;

    select coalesce(array_agg(qq.question_id order by qq.position asc), '{}') into v_existing_qids
    from public.quiz_quiz_questions qq
    where qq.quiz_id = update_quiz.quiz_id;

    v_norm_title := private.validate_quiz_inputs(
        title, subject_id, unit_id, max_attempts, question_ids,
        case
            when v_quiz.kind = 'live' then (not v_has_attempts and v_now < v_quiz.starts_at)
            else not v_has_attempts
        end
    );

    if v_quiz.kind = 'open' then
        if starts_at is not null
           or ends_at is not null
           or total_time_sec is not null
           or default_time_per_question_sec is not null
           or max_violations is not null
           or grace_minutes is not null
           or leaderboard_visibility is not null then
            raise exception 'Open quizzes cannot set live scheduling or timer fields'
                using errcode = '22023';
        end if;

        if v_has_attempts and (v_existing_qids is distinct from question_ids) then
            raise exception 'Cannot change questions on a quiz that already has student attempts'
                using errcode = '22023';
        end if;

        v_qset_locked := v_has_attempts;

        update public.quizzes qz
        set
            title = v_norm_title,
            unit_id = update_quiz.unit_id,
            shuffle_questions = coalesce(update_quiz.shuffle_questions, false),
            shuffle_options = coalesce(update_quiz.shuffle_options, false),
            max_attempts = update_quiz.max_attempts
        where qz.id = update_quiz.quiz_id;
    else
        if max_attempts is not null then
            raise exception 'Live quizzes do not use max_attempts'
                using errcode = '22023';
        end if;

        v_live_locked := v_has_attempts or (v_now >= v_quiz.starts_at);
        v_qset_locked := v_live_locked;

        if v_live_locked then
            if v_existing_qids is distinct from question_ids then
                raise exception 'Cannot change questions on a live quiz once it has started or has attempts'
                    using errcode = '22023';
            end if;

            if (starts_at is distinct from v_quiz.starts_at)
               or (ends_at is distinct from v_quiz.ends_at)
               or (total_time_sec is distinct from v_quiz.total_time_sec)
               or (default_time_per_question_sec is distinct from v_quiz.default_time_per_question_sec)
               or (max_violations is not null and max_violations is distinct from v_quiz.max_violations)
               or (grace_minutes is not null and grace_minutes is distinct from v_quiz.grace_minutes) then
                raise exception 'Live quiz schedule and timing cannot change once started or after attempts exist'
                    using errcode = '22023';
            end if;

            v_eff_visibility := coalesce(leaderboard_visibility, v_quiz.leaderboard_visibility);

            update public.quizzes qz
            set
                title = v_norm_title,
                leaderboard_visibility = v_eff_visibility
            where qz.id = update_quiz.quiz_id;
        else
            v_eff_starts_at := starts_at;
            v_eff_ends_at := ends_at;
            v_eff_total_time := total_time_sec;
            v_eff_default_q_time := default_time_per_question_sec;
            v_eff_max_violations := coalesce(max_violations, 3);
            v_eff_grace_minutes := coalesce(grace_minutes, 5);
            v_eff_visibility := coalesce(leaderboard_visibility, v_quiz.leaderboard_visibility);

            perform private.validate_live_quiz_config(
                v_eff_starts_at,
                v_eff_ends_at,
                v_eff_total_time,
                v_eff_default_q_time,
                v_eff_max_violations,
                v_eff_grace_minutes,
                question_ids,
                (v_eff_starts_at is distinct from v_quiz.starts_at),
                v_now
            );

            update public.quizzes qz
            set
                title = v_norm_title,
                unit_id = update_quiz.unit_id,
                default_time_per_question_sec = v_eff_default_q_time,
                total_time_sec = v_eff_total_time,
                shuffle_questions = coalesce(update_quiz.shuffle_questions, false),
                shuffle_options = coalesce(update_quiz.shuffle_options, false),
                max_violations = v_eff_max_violations,
                starts_at = v_eff_starts_at,
                ends_at = v_eff_ends_at,
                grace_minutes = v_eff_grace_minutes,
                leaderboard_visibility = v_eff_visibility
            where qz.id = update_quiz.quiz_id;
        end if;
    end if;

    if not v_qset_locked then
        delete from public.quiz_quiz_questions qq
        where qq.quiz_id = update_quiz.quiz_id;

        insert into public.quiz_quiz_questions (quiz_id, question_id, position)
        select update_quiz.quiz_id, t.qid, (t.pos - 1)::integer
        from unnest(question_ids) with ordinality as t(qid, pos);
    end if;

    return private.serialize_quiz_summary(update_quiz.quiz_id);
end;
$$;

-- RPC: set_quiz_status
-- Caller: active admin or active faculty (own quiz only).
-- Why: enforces quiz status transitions. Archiving is allowed any time. Publishing a live quiz
--      requires valid timing and is locked once starts_at is reached or attempts exist.
create or replace function public.set_quiz_status(
    quiz_id uuid,
    status public.quiz_status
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
    v_quiz public.quizzes;
    v_now timestamptz := now();
    v_qids uuid[];
    v_has_attempts boolean;
begin
    if v_caller_id is null then
        raise exception 'Authentication required'
            using errcode = '42501';
    end if;

    select p.* into v_caller
    from public.profiles p
    where p.id = v_caller_id;

    if not found or v_caller.status <> 'active' or v_caller.role not in ('faculty', 'admin') then
        raise exception 'Only active faculty or admins can change quiz status'
            using errcode = '42501';
    end if;

    if quiz_id is null or status is null then
        raise exception 'quiz_id and status are required'
            using errcode = '22023';
    end if;

    select qz.* into v_quiz
    from public.quizzes qz
    where qz.id = quiz_id
    for update;

    if not found then
        raise exception 'Quiz not found'
            using errcode = 'P0002';
    end if;

    if v_caller.role = 'faculty' and v_quiz.created_by <> v_caller_id then
        raise exception 'Faculty can only update status on their own quizzes'
            using errcode = '42501';
    end if;

    if status = 'draft' and v_quiz.status <> 'draft' then
        raise exception 'Published or archived quizzes cannot return to draft status'
            using errcode = '22023';
    end if;

    if status = 'published' then
        select coalesce(array_agg(qq.question_id order by qq.position asc), '{}') into v_qids
        from public.quiz_quiz_questions qq
        join public.quiz_questions q on q.id = qq.question_id
        where qq.quiz_id = set_quiz_status.quiz_id
          and q.removed = false;

        if coalesce(cardinality(v_qids), 0) < 1 then
            raise exception 'Publishing a quiz requires at least 1 active question'
                using errcode = '22023';
        end if;

        if v_quiz.kind = 'live' then
            select exists (
                select 1 from public.quiz_attempts a where a.quiz_id = set_quiz_status.quiz_id
            ) into v_has_attempts;

            if v_has_attempts or v_now >= v_quiz.starts_at then
                raise exception 'Cannot publish a live quiz once its start time has passed or attempts exist'
                    using errcode = '22023';
            end if;

            perform private.validate_live_quiz_config(
                v_quiz.starts_at,
                v_quiz.ends_at,
                v_quiz.total_time_sec,
                v_quiz.default_time_per_question_sec,
                coalesce(v_quiz.max_violations, 3),
                v_quiz.grace_minutes,
                v_qids,
                true,
                v_now
            );
        end if;
    end if;

    if v_quiz.status <> status then
        update public.quizzes qz
        set status = set_quiz_status.status
        where qz.id = set_quiz_status.quiz_id;
    end if;

    return private.serialize_quiz_summary(set_quiz_status.quiz_id);
end;
$$;

-- RPC: delete_quiz
-- Caller: active admin or active faculty (own quiz only).
-- Why: deletes draft quizzes that have zero attempts (and for live quizzes, before starts_at).
create or replace function public.delete_quiz(quiz_id uuid)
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
begin
    if v_caller_id is null then
        raise exception 'Authentication required'
            using errcode = '42501';
    end if;

    select p.* into v_caller
    from public.profiles p
    where p.id = v_caller_id;

    if not found or v_caller.status <> 'active' or v_caller.role not in ('faculty', 'admin') then
        raise exception 'Only active faculty or admins can delete quizzes'
            using errcode = '42501';
    end if;

    if quiz_id is null then
        raise exception 'quiz_id is required'
            using errcode = '22023';
    end if;

    select qz.* into v_quiz
    from public.quizzes qz
    where qz.id = quiz_id
    for update;

    if not found then
        raise exception 'Quiz not found'
            using errcode = 'P0002';
    end if;

    if v_caller.role = 'faculty' and v_quiz.created_by <> v_caller_id then
        raise exception 'Faculty can only delete their own quizzes'
            using errcode = '42501';
    end if;

    if v_quiz.status <> 'draft' then
        raise exception 'Only draft quizzes can be deleted'
            using errcode = '22023';
    end if;

    if exists (select 1 from public.quiz_attempts a where a.quiz_id = delete_quiz.quiz_id) then
        raise exception 'Cannot delete a quiz that has student attempts'
            using errcode = '22023';
    end if;

    delete from public.quizzes qz
    where qz.id = delete_quiz.quiz_id;

    return jsonb_build_object(
        'id', quiz_id,
        'deleted', true
    );
end;
$$;

-- ---------------------------------------------------------------------------
-- 4. Server clock RPC: get_server_time()
-- ---------------------------------------------------------------------------

-- RPC: get_server_time
-- Caller: any signed-in user (display countdown synchronization only).
-- Why: provides an authoritative server timestamp so UI countdowns match server deadlines.
create or replace function public.get_server_time()
returns timestamptz
language plpgsql
security definer
stable
set search_path = ''
as $$
declare
    v_caller_id uuid := auth.uid();
    v_caller public.profiles;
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

    return now();
end;
$$;

-- ---------------------------------------------------------------------------
-- 5. Attempt payload serializer, start_attempt, show_question, save_answer,
--    log_violation, submit_attempt
-- ---------------------------------------------------------------------------

-- Helper: serializes an attempt with server_now, hard-stop deadline, current_position,
--         per-question time limits, saved answers, and question/option order WITHOUT answer keys.
-- Caller: private helper used by start_attempt only.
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
            'server_now', now(),
            'deadline', case
                when qz.kind = 'live' and not a.is_replay
                    then private.compute_live_attempt_deadline(a.started_at, qz.total_time_sec, qz.ends_at)
                else null
            end,
            'current_position', a.current_position,
            'status', a.status,
            'is_replay', a.is_replay,
            'counts_for_leaderboard', a.counts_for_leaderboard,
            'violations', a.violations,
            'max_violations', case when qz.kind = 'live' and not a.is_replay then qz.max_violations else null end,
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

-- RPC: start_attempt
-- Caller: active user (student, faculty, or admin).
-- Why: starts or resumes an attempt, computing hard-stop deadline least(started_at + total_time_sec, ends_at),
--      grace-period leaderboard eligibility, post-window replay, and saving question/option order.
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
    v_hard_deadline timestamptz;
    v_submit_cutoff timestamptz;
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

    select a.* into v_existing
    from public.quiz_attempts a
    where a.quiz_id = quiz_id
      and a.user_id = v_caller_id
      and a.status = 'in_progress'
    for update;

    if found then
        if v_quiz.kind = 'live' and not v_existing.is_replay then
            v_hard_deadline := private.compute_live_attempt_deadline(
                v_existing.started_at, v_quiz.total_time_sec, v_quiz.ends_at
            );
            v_submit_cutoff := v_hard_deadline + interval '30 seconds';

            if v_now <= v_submit_cutoff then
                return private.serialize_attempt_payload(v_existing.id);
            else
                perform private.grade_and_finalize_attempt(
                    v_existing.id,
                    'auto_submitted'::public.attempt_status,
                    v_hard_deadline
                );
            end if;
        else
            return private.serialize_attempt_payload(v_existing.id);
        end if;
    end if;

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
        status,
        current_position
    )
    values (
        quiz_id,
        v_caller_id,
        v_now,
        v_question_count,
        v_counts_for_leaderboard,
        v_is_replay,
        'in_progress',
        0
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

-- RPC: show_question
-- Caller: attempt owner on an in_progress live non-replay attempt.
-- Why: enforces forward-only navigation (current_position or current_position + 1 only,
--      skipping allowed), stamps shown_at once on first display, and returns server_now
--      plus the question's own capped deadline.
create or replace function public.show_question(
    attempt_id uuid,
    "position" integer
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
    v_attempt_deadline timestamptz;
    v_q_limit integer;
    v_q_deadline timestamptz;
    v_pos integer := show_question."position";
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

    if attempt_id is null or v_pos is null then
        raise exception 'attempt_id and position are required'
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
        raise exception 'Only the attempt owner can advance questions'
            using errcode = '42501';
    end if;

    if v_attempt.status <> 'in_progress' then
        raise exception 'Cannot show questions on a finalized attempt'
            using errcode = '22023';
    end if;

    select qz.* into v_quiz
    from public.quizzes qz
    where qz.id = v_attempt.quiz_id;

    if v_quiz.kind <> 'live' or v_attempt.is_replay then
        raise exception 'show_question is only valid for active live quiz attempts'
            using errcode = '22023';
    end if;

    v_attempt_deadline := private.compute_live_attempt_deadline(
        v_attempt.started_at, v_quiz.total_time_sec, v_quiz.ends_at
    );

    if v_now > v_attempt_deadline then
        raise exception 'Attempt deadline exceeded'
            using errcode = '22023';
    end if;

    if v_pos not in (v_attempt.current_position, v_attempt.current_position + 1) then
        raise exception 'Live quizzes are forward-only: position must be current or next'
            using errcode = '22023';
    end if;

    select aq.* into v_aq
    from public.quiz_attempt_questions aq
    where aq.attempt_id = show_question.attempt_id
      and aq.position = v_pos
    for update;

    if not found then
        raise exception 'Question position not found in this attempt'
            using errcode = 'P0002';
    end if;

    if v_aq.shown_at is null then
        update public.quiz_attempt_questions aq
        set shown_at = v_now
        where aq.attempt_id = show_question.attempt_id
          and aq.position = v_pos
        returning aq.* into v_aq;
    end if;

    if v_pos <> v_attempt.current_position then
        update public.quiz_attempts a
        set current_position = v_pos
        where a.id = show_question.attempt_id
        returning a.* into v_attempt;
    end if;

    select q.* into v_q
    from public.quiz_questions q
    where q.id = v_aq.question_id;

    v_q_limit := coalesce(v_q.time_limit_sec, v_quiz.default_time_per_question_sec);
    if v_q_limit is not null then
        v_q_deadline := least(
            v_aq.shown_at + make_interval(secs => v_q_limit),
            v_attempt_deadline
        );
    else
        v_q_deadline := null;
    end if;

    return jsonb_build_object(
        'attempt_id', v_attempt.id,
        'question_id', v_aq.question_id,
        'position', v_aq.position,
        'server_now', v_now,
        'shown_at', v_aq.shown_at,
        'time_limit_sec', v_q_limit,
        'question_deadline', v_q_deadline,
        'attempt_deadline', v_attempt_deadline
    );
end;
$$;

-- RPC: save_answer
-- Caller: attempt owner (active user).
-- Why: saves selected options for the current question of a live attempt (enforcing hard-stop
--      attempt deadline and per-question time limit + 2s network tolerance), or any question on open/replay.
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
    v_attempt_deadline timestamptz;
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

    if v_quiz.kind = 'live' and not v_attempt.is_replay then
        if v_aq.position <> v_attempt.current_position then
            raise exception 'Can only save answers for the current question in a live quiz'
                using errcode = '22023';
        end if;
    end if;

    select q.* into v_q
    from public.quiz_questions q
    where q.id = question_id;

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

    if v_quiz.kind = 'live' and not v_attempt.is_replay then
        v_attempt_deadline := private.compute_live_attempt_deadline(
            v_attempt.started_at, v_quiz.total_time_sec, v_quiz.ends_at
        );

        if v_now > v_attempt_deadline then
            raise exception 'Attempt deadline exceeded'
                using errcode = '22023';
        end if;

        v_q_limit := coalesce(v_q.time_limit_sec, v_quiz.default_time_per_question_sec);
        if v_q_limit is not null and v_aq.shown_at is not null then
            if v_now > v_aq.shown_at + make_interval(secs => v_q_limit) + interval '2 seconds' then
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
-- Why: increments violations, records last_violation_at, auto-submits + grades at max_violations,
--      and is idempotent once the attempt has already been submitted/finalized.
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
        return jsonb_build_object(
            'attempt_id', v_attempt.id,
            'violations', v_attempt.violations,
            'auto_submitted', (v_attempt.status = 'auto_submitted'),
            'status', v_attempt.status,
            'last_violation_at', v_attempt.last_violation_at
        );
    end if;

    select qz.* into v_quiz
    from public.quizzes qz
    where qz.id = v_attempt.quiz_id;

    update public.quiz_attempts a
    set
        violations = a.violations + 1,
        last_violation_at = v_now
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
        'status', v_attempt.status,
        'last_violation_at', v_attempt.last_violation_at
    );
end;
$$;

-- RPC: submit_attempt
-- Caller: attempt owner (active user).
-- Why: rejects submissions after hard-stop deadline + 30 seconds grace for live attempts,
--      supports forfeit parameter, and grades answers on the server.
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
    v_submit_cutoff timestamptz;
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
        v_submit_cutoff := private.compute_live_attempt_deadline(
            v_attempt.started_at, v_quiz.total_time_sec, v_quiz.ends_at
        ) + interval '30 seconds';

        if v_now > v_submit_cutoff then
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

-- ---------------------------------------------------------------------------
-- 6. Answer unlock at ends_at + 30s: check_answer, get_attempt_review, list_my_attempts
-- ---------------------------------------------------------------------------

-- RPC: check_answer
-- Caller: active attempt owner whose attempt is currently in_progress.
-- Why: returns correctness + explanation only for open quizzes or live quizzes after
--      ends_at + 30 seconds (for all roles, including faculty), and rejects if the question
--      belongs to any published live quiz that has not passed ends_at + 30 seconds.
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

    -- For a live quiz, nothing is released before ends_at + 30s (including for non-replay
    -- students and replays started during the 30s submit grace window).
    if v_quiz.kind = 'live' and v_now <= v_quiz.ends_at + interval '30 seconds' then
        raise exception 'Answers are not available until the live quiz closes'
            using errcode = '42501';
    end if;

    if v_quiz.kind = 'live' and not v_attempt.is_replay then
        raise exception 'Answers are not available during a live quiz attempt'
            using errcode = '42501';
    end if;

    -- Cross-quiz safety check: deny if question belongs to any published live quiz not past ends_at + 30s.
    if exists (
        select 1
        from public.quiz_quiz_questions qq
        join public.quizzes qz on qz.id = qq.quiz_id
        where qq.question_id = check_answer.question_id
          and qz.kind = 'live'
          and qz.status = 'published'
          and v_now <= qz.ends_at + interval '30 seconds'
    ) then
        raise exception 'Answers are not available until the live quiz closes'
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

-- RPC: get_attempt_review
-- Caller: active attempt owner only (including faculty taking as student), after submission
--         and once answers unlock (open immediately; live only after ends_at + 30 seconds).
-- Why: prevents early finishers or staff test-takers from leaking live answers before close + grace.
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

    if not (v_quiz.kind = 'open' or v_now > v_quiz.ends_at + interval '30 seconds') then
        raise exception 'Answers are not available until the live quiz closes'
            using errcode = '42501';
    end if;

    select s.name into v_subject_name
    from public.subjects s
    where s.id = v_quiz.subject_id;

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

-- RPC: list_my_attempts
-- Caller: active signed-in user (own attempts only).
-- Why: returns attempt history with can_review aligned to the ends_at + 30s live unlock rule.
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
                    and (qz.kind = 'open' or v_now > qz.ends_at + interval '30 seconds')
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
-- 7. Leaderboard: top 50 + caller's own row/rank even outside top 50
-- ---------------------------------------------------------------------------

-- RPC: get_leaderboard
-- Caller: active user.
-- Why: returns top 50 ranked attempts plus the caller's own ranked row (even if ranked > 50)
--      for live quizzes with visibility != 'hidden', counting only submitted, ranked, non-replay attempts.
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
    with ranked as (
        select
            rank() over (order by a.score desc, a.time_taken_sec asc) as rank,
            row_number() over (order by a.score desc, a.time_taken_sec asc, a.submitted_at asc, a.id asc) as row_pos,
            a.user_id as raw_user_id,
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
    )
    select
        r.rank,
        r.user_id,
        r.display_name,
        r.score,
        r.total,
        r.time_taken_sec,
        r.submitted_at
    from ranked r
    where r.row_pos <= 50
       or r.raw_user_id = v_caller_id
    order by r.row_pos asc;
end;
$$;

-- ---------------------------------------------------------------------------
-- 8. Explicit least-privilege grants for every new or replaced RPC
-- ---------------------------------------------------------------------------

revoke all on function public.create_quiz(text, uuid, uuid, boolean, boolean, integer, uuid[], public.quiz_kind, timestamptz, timestamptz, integer, integer, integer, integer, public.leaderboard_visibility) from public, anon;
revoke all on function public.update_quiz(uuid, text, uuid, uuid, boolean, boolean, integer, uuid[], public.quiz_kind, timestamptz, timestamptz, integer, integer, integer, integer, public.leaderboard_visibility) from public, anon;
revoke all on function public.set_quiz_status(uuid, public.quiz_status) from public, anon;
revoke all on function public.delete_quiz(uuid) from public, anon;
revoke all on function public.get_server_time() from public, anon;
revoke all on function public.start_attempt(uuid) from public, anon;
revoke all on function public.show_question(uuid, integer) from public, anon;
revoke all on function public.save_answer(uuid, uuid, uuid[]) from public, anon;
revoke all on function public.log_violation(uuid) from public, anon;
revoke all on function public.submit_attempt(uuid, boolean) from public, anon;
revoke all on function public.check_answer(uuid, uuid, uuid) from public, anon;
revoke all on function public.get_attempt_review(uuid) from public, anon;
revoke all on function public.list_my_attempts(uuid) from public, anon;
revoke all on function public.get_leaderboard(uuid) from public, anon;

grant execute on function public.create_quiz(text, uuid, uuid, boolean, boolean, integer, uuid[], public.quiz_kind, timestamptz, timestamptz, integer, integer, integer, integer, public.leaderboard_visibility) to authenticated;
grant execute on function public.update_quiz(uuid, text, uuid, uuid, boolean, boolean, integer, uuid[], public.quiz_kind, timestamptz, timestamptz, integer, integer, integer, integer, public.leaderboard_visibility) to authenticated;
grant execute on function public.set_quiz_status(uuid, public.quiz_status) to authenticated;
grant execute on function public.delete_quiz(uuid) to authenticated;
grant execute on function public.get_server_time() to authenticated;
grant execute on function public.start_attempt(uuid) to authenticated;
grant execute on function public.show_question(uuid, integer) to authenticated;
grant execute on function public.save_answer(uuid, uuid, uuid[]) to authenticated;
grant execute on function public.log_violation(uuid) to authenticated;
grant execute on function public.submit_attempt(uuid, boolean) to authenticated;
grant execute on function public.check_answer(uuid, uuid, uuid) to authenticated;
grant execute on function public.get_attempt_review(uuid) to authenticated;
grant execute on function public.list_my_attempts(uuid) to authenticated;
grant execute on function public.get_leaderboard(uuid) to authenticated;
