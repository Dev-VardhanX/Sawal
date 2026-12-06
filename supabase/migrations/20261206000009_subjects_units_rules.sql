-- Migration: 20261206000009_subjects_units_rules.sql
-- Concern: Subject year/semester consistency, branch normalization, case-insensitive
--          uniqueness for active subjects and units, and admin merge_subjects RPC.

-- 1. Enforce year = (semester + 1) / 2 (integer division) on subjects.
alter table public.subjects
    drop constraint if exists subjects_year_matches_semester_chk;

alter table public.subjects
    add constraint subjects_year_matches_semester_chk
    check (year = ((semester + 1) / 2));

-- 2. Normalize branch (trim + collapse whitespace) and trim name on write.
-- Trigger helper: normalizes subject branch and name before insert or update.
-- Caller: Postgres trigger on public.subjects only; revoked from all API roles.
-- Why: prevents duplicate branches differing only by extra spaces or padding.
create or replace function private.normalize_subject_fields()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
    new.branch := regexp_replace(btrim(new.branch), '\s+', ' ', 'g');
    new.name := btrim(new.name);
    return new;
end;
$$;

-- Trigger helper: trims unit name before insert or update.
-- Caller: Postgres trigger on public.units only; revoked from all API roles.
-- Why: ensures unit uniqueness checks match trimmed names consistently.
create or replace function private.normalize_unit_fields()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
    new.name := btrim(new.name);
    return new;
end;
$$;

revoke all on function private.normalize_subject_fields() from public, anon, authenticated;
revoke all on function private.normalize_unit_fields() from public, anon, authenticated;

drop trigger if exists normalize_subjects_before_write on public.subjects;
create trigger normalize_subjects_before_write
    before insert or update on public.subjects
    for each row execute function private.normalize_subject_fields();

drop trigger if exists normalize_units_before_write on public.units;
create trigger normalize_units_before_write
    before insert or update on public.units
    for each row execute function private.normalize_unit_fields();

-- Normalize any existing rows before adding unique indexes.
update public.subjects
set branch = regexp_replace(btrim(branch), '\s+', ' ', 'g'),
    name = btrim(name);

update public.units
set name = btrim(name);

-- 3. Case-insensitive unique indexes for active subjects and per-subject units.
create unique index if not exists subjects_branch_sem_name_active_uidx
    on public.subjects (lower(branch), semester, lower(name))
    where archived = false;

create unique index if not exists units_subject_name_lower_uidx
    on public.units (subject_id, lower(name));

-- 4. Admin-only subject merge RPC.
-- RPC: merge_subjects
-- Caller: active admin only.
-- Why: atomically merges source subject's units, questions, and quizzes into target_id,
--      merging same-named (case-insensitive) units and appending distinct ones, then
--      deleting the empty source subject.
create or replace function public.merge_subjects(
    source_id uuid,
    target_id uuid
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
    v_src_exists boolean;
    v_tgt_exists boolean;
    v_next_pos integer;
    v_src_unit record;
    v_tgt_unit_id uuid;
    v_merged_units integer := 0;
    v_moved_units integer := 0;
    v_moved_questions integer := 0;
    v_moved_quizzes integer := 0;
begin
    if v_caller_id is null then
        raise exception 'Authentication required'
            using errcode = '42501';
    end if;

    select p.* into v_caller
    from public.profiles p
    where p.id = v_caller_id;

    if not found or v_caller.role <> 'admin' or v_caller.status <> 'active' then
        raise exception 'Only active admins can merge subjects'
            using errcode = '42501';
    end if;

    if source_id is null or target_id is null then
        raise exception 'source_id and target_id are required'
            using errcode = '22023';
    end if;

    if source_id = target_id then
        raise exception 'Cannot merge a subject into itself'
            using errcode = '22023';
    end if;

    -- Lock both subjects in deterministic UUID order to prevent deadlocks.
    perform 1
    from public.subjects s
    where s.id in (source_id, target_id)
    order by s.id
    for update;

    select exists (select 1 from public.subjects s where s.id = source_id) into v_src_exists;
    select exists (select 1 from public.subjects s where s.id = target_id) into v_tgt_exists;

    if not v_src_exists or not v_tgt_exists then
        raise exception 'Source or target subject not found'
            using errcode = 'P0002';
    end if;

    select coalesce(max(u.position) + 1, 0) into v_next_pos
    from public.units u
    where u.subject_id = target_id;

    for v_src_unit in
        select u.*
        from public.units u
        where u.subject_id = source_id
        order by u.position asc, u.created_at asc
        for update
    loop
        select u.id into v_tgt_unit_id
        from public.units u
        where u.subject_id = target_id
          and lower(u.name) = lower(v_src_unit.name)
        limit 1;

        if v_tgt_unit_id is not null then
            update public.quiz_questions q
            set unit_id = v_tgt_unit_id
            where q.unit_id = v_src_unit.id;

            update public.quizzes qz
            set unit_id = v_tgt_unit_id
            where qz.unit_id = v_src_unit.id;

            delete from public.units u
            where u.id = v_src_unit.id;

            v_merged_units := v_merged_units + 1;
        else
            update public.units u
            set
                subject_id = target_id,
                position = v_next_pos
            where u.id = v_src_unit.id;

            v_next_pos := v_next_pos + 1;
            v_moved_units := v_moved_units + 1;
        end if;
    end loop;

    update public.quiz_questions q
    set subject_id = target_id
    where q.subject_id = source_id;
    get diagnostics v_moved_questions = row_count;

    update public.quizzes qz
    set subject_id = target_id
    where qz.subject_id = source_id;
    get diagnostics v_moved_quizzes = row_count;

    delete from public.subjects s
    where s.id = source_id;

    return jsonb_build_object(
        'source_id', source_id,
        'target_id', target_id,
        'merged_units', v_merged_units,
        'moved_units', v_moved_units,
        'moved_questions', v_moved_questions,
        'moved_quizzes', v_moved_quizzes
    );
end;
$$;

revoke all on function public.merge_subjects(uuid, uuid) from public, anon;
grant execute on function public.merge_subjects(uuid, uuid) to authenticated;
