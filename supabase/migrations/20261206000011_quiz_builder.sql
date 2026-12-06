-- Migration: 20261206000011_quiz_builder.sql
-- Concern: Open quiz builder RPCs (create_quiz, update_quiz, set_quiz_status, delete_quiz),
--          question-set lock once attempts exist, published-quiz guard in remove_question,
--          and revoking direct writes on quizzes / quiz_quiz_questions from authenticated.

-- ---------------------------------------------------------------------------
-- 1. Helper: validate quiz inputs and normalize title
-- ---------------------------------------------------------------------------

-- Helper: validates quiz title, subject, optional unit, max_attempts, and ordered question_ids.
-- Caller: private helper used by create_quiz and update_quiz only; revoked from API roles.
-- Why: enforces uniform validation (length, bounds, duplicates, ownership/subject match) in one place.
create or replace function private.validate_quiz_inputs(
    p_title text,
    p_subject_id uuid,
    p_unit_id uuid,
    p_max_attempts integer,
    p_question_ids uuid[],
    p_require_non_removed boolean default true
)
returns text
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_title text := btrim(coalesce(p_title, ''));
    v_count integer;
    v_distinct_count integer;
    v_valid_count integer;
begin
    if char_length(v_title) not between 3 and 100 then
        raise exception 'Quiz title must be between 3 and 100 characters'
            using errcode = '22023';
    end if;

    if p_subject_id is null or not exists (
        select 1 from public.subjects s where s.id = p_subject_id
    ) then
        raise exception 'Subject not found'
            using errcode = 'P0002';
    end if;

    if p_unit_id is not null and not exists (
        select 1
        from public.units u
        where u.id = p_unit_id
          and u.subject_id = p_subject_id
    ) then
        raise exception 'Unit does not belong to the specified subject'
            using errcode = '22023';
    end if;

    if p_max_attempts is not null and p_max_attempts < 1 then
        raise exception 'Max attempts must be at least 1'
            using errcode = '22023';
    end if;

    v_count := coalesce(cardinality(p_question_ids), 0);
    if v_count not between 1 and 100 then
        raise exception 'Quiz must contain between 1 and 100 questions'
            using errcode = '22023';
    end if;

    if exists (select 1 from unnest(p_question_ids) as qid where qid is null) then
        raise exception 'Question IDs must not contain null'
            using errcode = '22023';
    end if;

    select count(distinct qid)::integer into v_distinct_count
    from unnest(p_question_ids) as qid;

    if v_distinct_count <> v_count then
        raise exception 'Duplicate questions are not allowed in a quiz'
            using errcode = '22023';
    end if;

    select count(*)::integer into v_valid_count
    from public.quiz_questions q
    where q.id = any(p_question_ids)
      and q.subject_id = p_subject_id
      and (not p_require_non_removed or q.removed = false);

    if v_valid_count <> v_count then
        raise exception 'Every question must exist, not be removed, and belong to this subject'
            using errcode = '22023';
    end if;

    return v_title;
end;
$$;

-- Helper: serializes a quiz summary and ordered question IDs for builder/status responses.
-- Caller: private helper used by create_quiz, update_quiz, and set_quiz_status only.
-- Why: returns quiz metadata and question IDs without exposing question text or answer keys.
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

revoke all on function private.validate_quiz_inputs(text, uuid, uuid, integer, uuid[], boolean) from public, anon, authenticated;
revoke all on function private.serialize_quiz_summary(uuid) from public, anon, authenticated;

-- ---------------------------------------------------------------------------
-- 2. Quiz builder RPCs: create_quiz, update_quiz, set_quiz_status, delete_quiz
-- ---------------------------------------------------------------------------

-- RPC: create_quiz
-- Caller: active faculty or active admin only.
-- Why: atomically creates an open draft quiz and its ordered quiz_quiz_questions rows
--      while enforcing subject/unit ownership, question validity, and title/count limits.
create or replace function public.create_quiz(
    title text,
    subject_id uuid,
    unit_id uuid,
    shuffle_questions boolean,
    shuffle_options boolean,
    max_attempts integer,
    question_ids uuid[]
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
    v_norm_title text;
    v_subject_archived boolean;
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

    insert into public.quizzes (
        title,
        subject_id,
        unit_id,
        kind,
        shuffle_questions,
        shuffle_options,
        max_attempts,
        status,
        created_by
    )
    values (
        v_norm_title,
        subject_id,
        unit_id,
        'open',
        coalesce(shuffle_questions, false),
        coalesce(shuffle_options, false),
        max_attempts,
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
-- Caller: active admin (any open quiz) or active faculty (own open quiz only).
-- Why: updates open quiz settings and question set atomically, and locks the question set
--      once any student attempt exists for the quiz (title and toggles remain editable).
create or replace function public.update_quiz(
    quiz_id uuid,
    title text,
    subject_id uuid,
    unit_id uuid,
    shuffle_questions boolean,
    shuffle_options boolean,
    max_attempts integer,
    question_ids uuid[]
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
    v_norm_title text;
    v_has_attempts boolean;
    v_existing_qids uuid[];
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

    if v_quiz.kind <> 'open' then
        raise exception 'Only open quizzes can be edited in this builder'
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

    if v_has_attempts and (v_existing_qids is distinct from question_ids) then
        raise exception 'Cannot change questions on a quiz that already has student attempts'
            using errcode = '22023';
    end if;

    v_norm_title := private.validate_quiz_inputs(
        title, subject_id, unit_id, max_attempts, question_ids, not v_has_attempts
    );

    update public.quizzes qz
    set
        title = v_norm_title,
        unit_id = update_quiz.unit_id,
        shuffle_questions = coalesce(update_quiz.shuffle_questions, false),
        shuffle_options = coalesce(update_quiz.shuffle_options, false),
        max_attempts = update_quiz.max_attempts
    where qz.id = update_quiz.quiz_id;

    if not v_has_attempts then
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
-- Why: enforces quiz status transitions (publishing requires >= 1 question; published/archived
--      cannot revert to draft; archived can be re-published).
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
    v_qcount integer;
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
        select count(*)::integer into v_qcount
        from public.quiz_quiz_questions qq
        join public.quiz_questions q on q.id = qq.question_id
        where qq.quiz_id = set_quiz_status.quiz_id
          and q.removed = false;

        if v_qcount < 1 then
            raise exception 'Publishing a quiz requires at least 1 active question'
                using errcode = '22023';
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
-- Why: deletes draft quizzes that have zero attempts; blocks deleting published/archived
--      or attempted quizzes so historical results remain intact.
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

revoke all on function public.create_quiz(text, uuid, uuid, boolean, boolean, integer, uuid[]) from public, anon;
revoke all on function public.update_quiz(uuid, text, uuid, uuid, boolean, boolean, integer, uuid[]) from public, anon;
revoke all on function public.set_quiz_status(uuid, public.quiz_status) from public, anon;
revoke all on function public.delete_quiz(uuid) from public, anon;

grant execute on function public.create_quiz(text, uuid, uuid, boolean, boolean, integer, uuid[]) to authenticated;
grant execute on function public.update_quiz(uuid, text, uuid, uuid, boolean, boolean, integer, uuid[]) to authenticated;
grant execute on function public.set_quiz_status(uuid, public.quiz_status) to authenticated;
grant execute on function public.delete_quiz(uuid) to authenticated;

-- ---------------------------------------------------------------------------
-- 3. Revoke direct write privileges on quizzes & quiz_quiz_questions
-- ---------------------------------------------------------------------------

drop policy if exists quizzes_insert_faculty_or_admin on public.quizzes;
drop policy if exists quizzes_update_owner_or_admin on public.quizzes;
drop policy if exists quizzes_delete_owner_draft_or_admin on public.quizzes;

drop policy if exists quiz_quiz_questions_insert_owner_or_admin on public.quiz_quiz_questions;
drop policy if exists quiz_quiz_questions_update_owner_or_admin on public.quiz_quiz_questions;
drop policy if exists quiz_quiz_questions_delete_owner_or_admin on public.quiz_quiz_questions;

revoke insert, update, delete on table public.quizzes from authenticated;
revoke insert, update, delete on table public.quiz_quiz_questions from authenticated;

-- ---------------------------------------------------------------------------
-- 4. Update remove_question: block faculty if question belongs to a published quiz
-- ---------------------------------------------------------------------------

-- RPC: remove_question
-- Caller: active admin (any question) or active faculty (own questions not in a published quiz).
-- Why: prevents faculty from soft-deleting a question while a published quiz depends on it;
--      admins retain override moderation capability.
create or replace function public.remove_question(question_id uuid)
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
begin
    if v_caller_id is null then
        raise exception 'Authentication required'
            using errcode = '42501';
    end if;

    select p.* into v_caller
    from public.profiles p
    where p.id = v_caller_id;

    if not found or v_caller.status <> 'active' or v_caller.role not in ('faculty', 'admin') then
        raise exception 'Only active faculty or admins can remove questions'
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

    if v_caller.role = 'faculty' and v_q.created_by <> v_caller_id then
        raise exception 'Faculty can only remove their own questions'
            using errcode = '42501';
    end if;

    if v_caller.role = 'faculty' and exists (
        select 1
        from public.quiz_quiz_questions qq
        join public.quizzes qz on qz.id = qq.quiz_id
        where qq.question_id = remove_question.question_id
          and qz.status = 'published'
    ) then
        raise exception 'Cannot remove question because it is used in a published quiz'
            using errcode = '42501';
    end if;

    if not v_q.removed then
        update public.quiz_questions q
        set removed = true
        where q.id = remove_question.question_id
        returning q.* into v_q;
    end if;

    return jsonb_build_object(
        'id', v_q.id,
        'removed', v_q.removed,
        'updated_at', v_q.updated_at
    );
end;
$$;
