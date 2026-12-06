-- Migration: 20261206000010_question_images_and_remove.sql
-- Concern: Storage bucket & policies for question images, path-only image_url rules,
--          optional body when image_url is set, form limits (time/explanation),
--          remove_question() RPC, and revoking direct UPDATE on quiz_questions.

-- ---------------------------------------------------------------------------
-- 1. Storage bucket: question-images
-- ---------------------------------------------------------------------------

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values (
    'question-images',
    'question-images',
    true,
    307200, -- 300 KB
    array['image/jpeg', 'image/png', 'image/webp']
)
on conflict (id) do update
set
    name = excluded.name,
    public = excluded.public,
    file_size_limit = excluded.file_size_limit,
    allowed_mime_types = excluded.allowed_mime_types;

-- Storage policies for bucket 'question-images' on storage.objects.
-- Paths must follow {user_id}/{uuid}.{ext}.

drop policy if exists "question_images_public_read" on storage.objects;
-- Policy: question_images_public_read
-- Who: public (anon and authenticated).
-- Why: bucket is public read so students and staff can render question/option images.
create policy "question_images_public_read"
    on storage.objects
    for select
    to public
    using (bucket_id = 'question-images');

drop policy if exists "question_images_insert_faculty_or_admin" on storage.objects;
-- Policy: question_images_insert_faculty_or_admin
-- Who: active faculty (only under their own {auth.uid()}/{uuid}.{ext} prefix) or active admin.
-- Why: students, pending/rejected faculty, and anon cannot upload; faculty cannot write under another user's prefix.
create policy "question_images_insert_faculty_or_admin"
    on storage.objects
    for insert
    to authenticated
    with check (
        bucket_id = 'question-images'
        and (
            (
                private.is_active_faculty()
                and name ~ (
                    '^' || auth.uid()::text ||
                    '/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\.(jpg|jpeg|png|webp)$'
                )
            )
            or (
                private.is_active_admin()
                and name ~ '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\.(jpg|jpeg|png|webp)$'
            )
        )
    );

drop policy if exists "question_images_update_owner_or_admin" on storage.objects;
-- Policy: question_images_update_owner_or_admin
-- Who: active admin (any object in bucket) or active faculty (only objects under own user_id prefix).
-- Why: prevents faculty from overwriting another author's uploaded image or moving outside their folder.
create policy "question_images_update_owner_or_admin"
    on storage.objects
    for update
    to authenticated
    using (
        bucket_id = 'question-images'
        and (
            private.is_active_admin()
            or (private.is_active_faculty() and starts_with(name, auth.uid()::text || '/'))
        )
    )
    with check (
        bucket_id = 'question-images'
        and (
            private.is_active_admin()
            or (
                private.is_active_faculty()
                and name ~ (
                    '^' || auth.uid()::text ||
                    '/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\.(jpg|jpeg|png|webp)$'
                )
            )
        )
    );

drop policy if exists "question_images_delete_owner_or_admin" on storage.objects;
-- Policy: question_images_delete_owner_or_admin
-- Who: active admin (any object in bucket) or active faculty (only objects under own user_id prefix).
-- Why: allows failed-save rollback and owner cleanup without risking other authors' images.
create policy "question_images_delete_owner_or_admin"
    on storage.objects
    for delete
    to authenticated
    using (
        bucket_id = 'question-images'
        and (
            private.is_active_admin()
            or (private.is_active_faculty() and starts_with(name, auth.uid()::text || '/'))
        )
    );

-- ---------------------------------------------------------------------------
-- 2. Question & option constraints: image-only questions, path-only image_url, limits
-- ---------------------------------------------------------------------------

-- Allow body to be null when an image_url is provided.
alter table public.quiz_questions
    alter column body drop not null;

-- Drop old inline CHECK constraint(s) on quiz_questions.body and time_limit_sec dynamically.
do $$
declare
    v_con text;
begin
    for v_con in
        select c.conname
        from pg_constraint c
        where c.conrelid = 'public.quiz_questions'::regclass
          and c.contype = 'c'
          and (
              pg_get_constraintdef(c.oid) ilike '%char_length(btrim(body))%'
              or pg_get_constraintdef(c.oid) ilike '%time_limit_sec%'
          )
    loop
        execute format('alter table public.quiz_questions drop constraint if exists %I', v_con);
    end loop;

    for v_con in
        select c.conname
        from pg_constraint c
        where c.conrelid = 'public.quiz_answer_keys'::regclass
          and c.contype = 'c'
          and pg_get_constraintdef(c.oid) ilike '%explanation%'
    loop
        execute format('alter table public.quiz_answer_keys drop constraint if exists %I', v_con);
    end loop;
end $$;

alter table public.quiz_questions
    drop constraint if exists quiz_questions_body_len_chk,
    drop constraint if exists quiz_questions_body_or_image_chk,
    drop constraint if exists quiz_questions_image_path_chk,
    drop constraint if exists quiz_questions_time_limit_chk;

alter table public.quiz_questions
    add constraint quiz_questions_body_len_chk
        check (body is null or char_length(btrim(body)) <= 4000),
    add constraint quiz_questions_body_or_image_chk
        check (
            (body is not null and char_length(btrim(body)) > 0)
            or (image_url is not null and char_length(btrim(image_url)) > 0)
        ),
    add constraint quiz_questions_image_path_chk
        check (
            image_url is null
            or (
                char_length(btrim(image_url)) between 1 and 1000
                and image_url !~* '^(https?://|data:|file:|content:|/)'
                and position('..' in image_url) = 0
            )
        ),
    add constraint quiz_questions_time_limit_chk
        check (time_limit_sec is null or time_limit_sec between 5 and 600);

alter table public.quiz_options
    drop constraint if exists quiz_options_image_path_chk;

alter table public.quiz_options
    add constraint quiz_options_image_path_chk
        check (
            image_url is null
            or (
                char_length(btrim(image_url)) between 1 and 1000
                and image_url !~* '^(https?://|data:|file:|content:|/)'
                and position('..' in image_url) = 0
            )
        );

alter table public.quiz_answer_keys
    drop constraint if exists quiz_answer_keys_explanation_len_chk;

alter table public.quiz_answer_keys
    add constraint quiz_answer_keys_explanation_len_chk
        check (explanation is null or char_length(btrim(explanation)) <= 1000);

-- Update private.validate_question_inputs so RPC validation matches the tightened constraints:
-- - Question body is optional if image_url is provided (max 4000 chars)
-- - Question and option image_url must store storage PATHS only (no full URLs)
-- - Explanation max 1000 chars; per-question time_limit_sec in 5..600 seconds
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
    v_body text := nullif(btrim(coalesce(p_body, '')), '');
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

    if v_body is null and v_image_url is null then
        raise exception 'Question body or image is required'
            using errcode = '22023';
    end if;

    if v_body is not null and char_length(v_body) > 4000 then
        raise exception 'Question body must be at most 4000 characters'
            using errcode = '22023';
    end if;

    if v_explanation is not null and char_length(v_explanation) > 1000 then
        raise exception 'Explanation must be at most 1000 characters'
            using errcode = '22023';
    end if;

    if v_image_url is not null then
        if char_length(v_image_url) > 1000 then
            raise exception 'Question image_url must be at most 1000 characters'
                using errcode = '22023';
        end if;
        if v_image_url ~* '^(https?://|data:|file:|content:|/)' or position('..' in v_image_url) > 0 then
            raise exception 'Question image_url must be a relative storage path, not a URL'
                using errcode = '22023';
        end if;
    end if;

    if p_time_limit_sec is not null and p_time_limit_sec not between 5 and 600 then
        raise exception 'Per-question time limit must be between 5 and 600 seconds'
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

        if v_opt_img is not null then
            if char_length(v_opt_img) > 1000 then
                raise exception 'Option % image_url must be at most 1000 characters', v_i + 1
                    using errcode = '22023';
            end if;
            if v_opt_img ~* '^(https?://|data:|file:|content:|/)' or position('..' in v_opt_img) > 0 then
                raise exception 'Option % image_url must be a relative storage path, not a URL', v_i + 1
                    using errcode = '22023';
            end if;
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

revoke all on function private.validate_question_inputs(text, jsonb, integer[], text, text, public.question_type, integer) from public, anon, authenticated;

-- ---------------------------------------------------------------------------
-- 3 & 4. remove_question RPC and revoke direct UPDATE on quiz_questions
-- ---------------------------------------------------------------------------

-- RPC: remove_question
-- Caller: active admin (any question) or active faculty (own questions only).
-- Why: centralizes question soft-deletion (removed = true) in a security definer RPC
--      so direct UPDATE privileges on quiz_questions can be revoked from authenticated.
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

revoke all on function public.remove_question(uuid) from public, anon;
grant execute on function public.remove_question(uuid) to authenticated;

-- Tighten: remove direct UPDATE privilege and policy on public.quiz_questions.
-- Edits go through update_question(), soft removals through remove_question().
drop policy if exists quiz_questions_update_owner_or_admin on public.quiz_questions;
revoke update on table public.quiz_questions from authenticated;
