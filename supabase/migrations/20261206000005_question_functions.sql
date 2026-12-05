-- Migration: 20261206000005_question_functions.sql
-- Concern: Atomic question creation and update RPC functions (question + options + answer key).

-- Helper: validates question inputs and normalizes option entries.
-- Caller: private helper used by create_question and update_question only.
-- Why: keeps validation rules uniform across create and update without duplicating checks.
create or replace function private.validate_question_inputs(
    p_body text,
    p_options jsonb,
    p_correct_indices integer[],
    p_explanation text,
    p_image_url text,
    p_type public.question_type,
    p_time_limit_sec integer
)
returns table (
    norm_body text,
    norm_explanation text,
    norm_image_url text,
    norm_correct_indices integer[]
)
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_body text := btrim(coalesce(p_body, ''));
    v_explanation text := nullif(btrim(coalesce(p_explanation, '')), '');
    v_image_url text := nullif(btrim(coalesce(p_image_url, '')), '');
    v_opt_count integer;
    v_i integer;
    v_elem jsonb;
    v_opt_body text;
    v_opt_img text;
    v_dedup integer[];
    v_idx integer;
begin
    if p_type is null then
        raise exception 'Question type is required'
            using errcode = '22023';
    end if;

    if char_length(v_body) not between 1 and 4000 then
        raise exception 'Question body must be between 1 and 4000 characters'
            using errcode = '22023';
    end if;

    if v_explanation is not null and char_length(v_explanation) > 4000 then
        raise exception 'Explanation must be at most 4000 characters'
            using errcode = '22023';
    end if;

    if v_image_url is not null and char_length(v_image_url) > 1000 then
        raise exception 'Question image_url must be at most 1000 characters'
            using errcode = '22023';
    end if;

    if p_time_limit_sec is not null and p_time_limit_sec not between 5 and 3600 then
        raise exception 'Per-question time limit must be between 5 and 3600 seconds'
            using errcode = '22023';
    end if;

    if p_options is null or jsonb_typeof(p_options) <> 'array' then
        raise exception 'Options must be a JSON array'
            using errcode = '22023';
    end if;

    v_opt_count := jsonb_array_length(p_options);
    if p_type = 'truefalse' then
        if v_opt_count <> 2 then
            raise exception 'True/false questions must have exactly 2 options'
                using errcode = '22023';
        end if;
    else
        if v_opt_count not between 2 and 4 then
            raise exception 'Questions must have between 2 and 4 options'
                using errcode = '22023';
        end if;
    end if;

    for v_i in 0 .. (v_opt_count - 1) loop
        v_elem := p_options -> v_i;
        if v_elem is null or jsonb_typeof(v_elem) <> 'object' then
            raise exception 'Each option must be a JSON object'
                using errcode = '22023';
        end if;

        v_opt_body := nullif(btrim(coalesce(v_elem ->> 'body', '')), '');
        v_opt_img := nullif(btrim(coalesce(v_elem ->> 'image_url', '')), '');

        if v_opt_body is null and v_opt_img is null then
            raise exception 'Option % must have body text or an image_url', v_i + 1
                using errcode = '22023';
        end if;

        if v_opt_body is not null and char_length(v_opt_body) > 1000 then
            raise exception 'Option % body must be at most 1000 characters', v_i + 1
                using errcode = '22023';
        end if;

        if v_opt_img is not null and char_length(v_opt_img) > 1000 then
            raise exception 'Option % image_url must be at most 1000 characters', v_i + 1
                using errcode = '22023';
        end if;
    end loop;

    if p_correct_indices is null or cardinality(p_correct_indices) = 0 then
        raise exception 'At least one correct option index is required'
            using errcode = '22023';
    end if;

    select array_agg(distinct x order by x) into v_dedup
    from unnest(p_correct_indices) as x;

    if v_dedup is null or exists (select 1 from unnest(p_correct_indices) as x where x is null) then
        raise exception 'Correct option indices must not contain null'
            using errcode = '22023';
    end if;

    foreach v_idx in array v_dedup loop
        if v_idx < 0 or v_idx >= v_opt_count then
            raise exception 'Correct option index % is out of bounds (0..%)', v_idx, v_opt_count - 1
                using errcode = '22023';
        end if;
    end loop;

    if p_type in ('single', 'truefalse') and cardinality(v_dedup) <> 1 then
        raise exception 'Single-answer questions must have exactly one correct option'
            using errcode = '22023';
    end if;

    return query select v_body, v_explanation, v_image_url, v_dedup;
end;
$$;

-- Helper: returns question + options + answer key JSON payload for the authoring caller.
-- Caller: private helper used by create_question and update_question only.
-- Why: centralizes return structure without duplicating serialization queries.
create or replace function private.serialize_question_with_key(p_question_id uuid)
returns jsonb
language sql
security definer
stable
set search_path = ''
as $$
    select jsonb_build_object(
        'id', q.id,
        'subject_id', q.subject_id,
        'unit_id', q.unit_id,
        'body', q.body,
        'image_url', q.image_url,
        'type', q.type,
        'time_limit_sec', q.time_limit_sec,
        'lock_option_order', q.lock_option_order,
        'created_by', q.created_by,
        'removed', q.removed,
        'updated_at', q.updated_at,
        'options', coalesce((
            select jsonb_agg(
                jsonb_build_object(
                    'id', o.id,
                    'body', o.body,
                    'image_url', o.image_url,
                    'position', o.position
                )
                order by o.position asc
            )
            from public.quiz_options o
            where o.question_id = q.id
        ), '[]'::jsonb),
        'correct_option_ids', ak.correct_option_ids,
        'explanation', ak.explanation
    )
    from public.quiz_questions q
    join public.quiz_answer_keys ak on ak.question_id = q.id
    where q.id = p_question_id;
$$;

revoke all on function private.validate_question_inputs(text, jsonb, integer[], text, text, public.question_type, integer) from public, anon, authenticated;
revoke all on function private.serialize_question_with_key(uuid) from public, anon, authenticated;

-- RPC: create_question
-- Caller: active faculty or active admin only.
-- Why: atomically creates the question, its 2-4 options, and its answer key
--      in one transaction while validating role, status, subject/unit, and keys.
create or replace function public.create_question(
    subject_id uuid,
    unit_id uuid,
    body text,
    options jsonb,
    correct_indices integer[],
    explanation text default null,
    image_url text default null,
    type public.question_type default 'single',
    time_limit_sec integer default null,
    lock_option_order boolean default false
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
    v_subject_archived boolean;
    v_norm record;
    v_question_id uuid;
    v_opt_count integer;
    v_i integer;
    v_elem jsonb;
    v_opt_id uuid;
    v_correct_ids uuid[] := '{}';
begin
    if v_caller_id is null then
        raise exception 'Authentication required'
            using errcode = '42501';
    end if;

    select p.* into v_caller
    from public.profiles p
    where p.id = v_caller_id;

    if not found or v_caller.status <> 'active' or v_caller.role not in ('faculty', 'admin') then
        raise exception 'Only active faculty or admins can create questions'
            using errcode = '42501';
    end if;

    if subject_id is null then
        raise exception 'subject_id is required'
            using errcode = '22023';
    end if;

    select s.archived into v_subject_archived
    from public.subjects s
    where s.id = subject_id;

    if not found then
        raise exception 'Subject not found'
            using errcode = 'P0002';
    end if;

    if v_subject_archived then
        raise exception 'Cannot add questions to an archived subject'
            using errcode = '22023';
    end if;

    if unit_id is not null and not exists (
        select 1 from public.units u where u.id = unit_id and u.subject_id = subject_id
    ) then
        raise exception 'Unit does not belong to the specified subject'
            using errcode = '22023';
    end if;

    select * into v_norm
    from private.validate_question_inputs(
        body, options, correct_indices, explanation, image_url, type, time_limit_sec
    );

    insert into public.quiz_questions (
        subject_id, unit_id, body, image_url, type, time_limit_sec, lock_option_order, created_by
    )
    values (
        subject_id,
        unit_id,
        v_norm.norm_body,
        v_norm.norm_image_url,
        type,
        time_limit_sec,
        coalesce(lock_option_order, false),
        v_caller_id
    )
    returning id into v_question_id;

    v_opt_count := jsonb_array_length(options);
    for v_i in 0 .. (v_opt_count - 1) loop
        v_elem := options -> v_i;
        insert into public.quiz_options (question_id, body, image_url, position)
        values (
            v_question_id,
            nullif(btrim(coalesce(v_elem ->> 'body', '')), ''),
            nullif(btrim(coalesce(v_elem ->> 'image_url', '')), ''),
            v_i::smallint
        )
        returning id into v_opt_id;

        if v_i = any(v_norm.norm_correct_indices) then
            v_correct_ids := array_append(v_correct_ids, v_opt_id);
        end if;
    end loop;

    insert into public.quiz_answer_keys (question_id, correct_option_ids, explanation)
    values (v_question_id, v_correct_ids, v_norm.norm_explanation);

    return private.serialize_question_with_key(v_question_id);
end;
$$;

-- RPC: update_question
-- Caller: active admin (any question) or active faculty (own non-removed question).
-- Why: atomically updates question text, options, and answer key in one transaction
--      while preserving referenced option IDs when attempts already exist.
create or replace function public.update_question(
    question_id uuid,
    unit_id uuid,
    body text,
    options jsonb,
    correct_indices integer[],
    explanation text default null,
    image_url text default null,
    type public.question_type default 'single',
    time_limit_sec integer default null,
    lock_option_order boolean default false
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
    v_norm record;
    v_has_attempts boolean;
    v_opt_count integer;
    v_i integer;
    v_elem jsonb;
    v_raw_opt_id text;
    v_opt_id uuid;
    v_kept_ids uuid[] := '{}';
    v_correct_ids uuid[] := '{}';
begin
    if v_caller_id is null then
        raise exception 'Authentication required'
            using errcode = '42501';
    end if;

    select p.* into v_caller
    from public.profiles p
    where p.id = v_caller_id;

    if not found or v_caller.status <> 'active' or v_caller.role not in ('faculty', 'admin') then
        raise exception 'Only active faculty or admins can update questions'
            using errcode = '42501';
    end if;

    if question_id is null then
        raise exception 'question_id is required'
            using errcode = '22023';
    end if;

    select q.* into v_q
    from public.quiz_questions q
    where q.id = question_id
    for update;

    if not found then
        raise exception 'Question not found'
            using errcode = 'P0002';
    end if;

    if v_caller.role = 'faculty' and (v_q.created_by <> v_caller_id or v_q.removed) then
        raise exception 'Faculty can only edit their own active questions'
            using errcode = '42501';
    end if;

    if unit_id is not null and not exists (
        select 1 from public.units u where u.id = unit_id and u.subject_id = v_q.subject_id
    ) then
        raise exception 'Unit does not belong to the question subject'
            using errcode = '22023';
    end if;

    select * into v_norm
    from private.validate_question_inputs(
        body, options, correct_indices, explanation, image_url, type, time_limit_sec
    );

    select exists (
        select 1
        from public.quiz_attempt_questions aq
        where aq.question_id = question_id
    ) into v_has_attempts;

    v_opt_count := jsonb_array_length(options);

    -- Check which existing option IDs are preserved in the payload.
    for v_i in 0 .. (v_opt_count - 1) loop
        v_elem := options -> v_i;
        v_raw_opt_id := nullif(btrim(coalesce(v_elem ->> 'id', '')), '');
        if v_raw_opt_id is not null then
            v_opt_id := v_raw_opt_id::uuid;
            if not exists (
                select 1 from public.quiz_options o
                where o.id = v_opt_id and o.question_id = question_id
            ) then
                raise exception 'Option id % does not belong to this question', v_opt_id
                    using errcode = '22023';
            end if;
            v_kept_ids := array_append(v_kept_ids, v_opt_id);
        end if;
    end loop;

    if v_has_attempts and exists (
        select 1
        from public.quiz_options o
        where o.question_id = question_id
          and not (o.id = any(v_kept_ids))
    ) then
        raise exception 'Cannot remove or replace options on a question that already has attempts; include existing option ids'
            using errcode = '22023';
    end if;

    update public.quiz_questions q
    set
        unit_id = update_question.unit_id,
        body = v_norm.norm_body,
        image_url = v_norm.norm_image_url,
        type = update_question.type,
        time_limit_sec = update_question.time_limit_sec,
        lock_option_order = coalesce(update_question.lock_option_order, false)
    where q.id = update_question.question_id;

    -- Remove dropped options first (if any, only possible when v_has_attempts is false)
    -- and temporarily shift kept option positions out of 0..9 to avoid unique collisions.
    delete from public.quiz_options o
    where o.question_id = question_id
      and not (o.id = any(v_kept_ids));

    if cardinality(v_kept_ids) > 0 then
        -- Temporarily drop unique constraint effect by shifting positions isn't valid with check < 10;
        -- instead delete unkept above and update kept IDs via negative-free staging? Wait: position check is 0..9.
        -- Let's shift to 5..9? No, what if there are 4 options and kept has 4? Use unique index?
        -- Actually we can delete and re-insert when v_has_attempts = false, OR when v_has_attempts = true
        -- defer/use two-pass? Wait: if 4 options swap positions (0..3 -> 3..0), position check < 10 allows 4..9!
        -- Wait: 4 options at 0..3 -> shift by +5 puts them at 5..8, which satisfies 0 <= position < 10!
        update public.quiz_options o
        set position = (o.position + 5)::smallint
        where o.question_id = question_id
          and o.id = any(v_kept_ids)
          and o.position < 5;
    end if;

    for v_i in 0 .. (v_opt_count - 1) loop
        v_elem := options -> v_i;
        v_raw_opt_id := nullif(btrim(coalesce(v_elem ->> 'id', '')), '');
        if v_raw_opt_id is not null then
            v_opt_id := v_raw_opt_id::uuid;
            update public.quiz_options o
            set
                body = nullif(btrim(coalesce(v_elem ->> 'body', '')), ''),
                image_url = nullif(btrim(coalesce(v_elem ->> 'image_url', '')), ''),
                position = v_i::smallint
            where o.id = v_opt_id;
        else
            insert into public.quiz_options (question_id, body, image_url, position)
            values (
                question_id,
                nullif(btrim(coalesce(v_elem ->> 'body', '')), ''),
                nullif(btrim(coalesce(v_elem ->> 'image_url', '')), ''),
                v_i::smallint
            )
            returning id into v_opt_id;
        end if;

        if v_i = any(v_norm.norm_correct_indices) then
            v_correct_ids := array_append(v_correct_ids, v_opt_id);
        end if;
    end loop;

    update public.quiz_answer_keys ak
    set
        correct_option_ids = v_correct_ids,
        explanation = v_norm.norm_explanation
    where ak.question_id = question_id;

    return private.serialize_question_with_key(question_id);
end;
$$;

revoke all on function public.create_question(uuid, uuid, text, jsonb, integer[], text, text, public.question_type, integer, boolean) from public, anon;
revoke all on function public.update_question(uuid, uuid, text, jsonb, integer[], text, text, public.question_type, integer, boolean) from public, anon;

grant execute on function public.create_question(uuid, uuid, text, jsonb, integer[], text, text, public.question_type, integer, boolean) to authenticated;
grant execute on function public.update_question(uuid, uuid, text, jsonb, integer[], text, text, public.question_type, integer, boolean) to authenticated;
