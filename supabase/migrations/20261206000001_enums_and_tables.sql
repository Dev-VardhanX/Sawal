-- Migration: 20261206000001_enums_and_tables.sql
-- Concern: Core enums, tables, foreign keys, check constraints, unique constraints,
--          indexes, and updated_at triggers for the Sawal quiz application.

create extension if not exists pgcrypto with schema extensions;

-- ---------------------------------------------------------------------------
-- Enums
-- ---------------------------------------------------------------------------

do $$
begin
    if not exists (select 1 from pg_type where typname = 'user_role' and typnamespace = 'public'::regnamespace) then
        create type public.user_role as enum ('student', 'faculty', 'admin');
    end if;

    -- Deviation documented in report: 'incomplete' added for newly registered
    -- auth.users rows prior to completing student onboarding or requesting faculty.
    if not exists (select 1 from pg_type where typname = 'account_status' and typnamespace = 'public'::regnamespace) then
        create type public.account_status as enum ('incomplete', 'pending', 'active', 'rejected');
    end if;

    if not exists (select 1 from pg_type where typname = 'question_type' and typnamespace = 'public'::regnamespace) then
        create type public.question_type as enum ('single', 'multi', 'truefalse');
    end if;

    if not exists (select 1 from pg_type where typname = 'quiz_kind' and typnamespace = 'public'::regnamespace) then
        create type public.quiz_kind as enum ('live', 'open');
    end if;

    if not exists (select 1 from pg_type where typname = 'quiz_status' and typnamespace = 'public'::regnamespace) then
        create type public.quiz_status as enum ('draft', 'published', 'archived');
    end if;

    if not exists (select 1 from pg_type where typname = 'leaderboard_visibility' and typnamespace = 'public'::regnamespace) then
        create type public.leaderboard_visibility as enum ('names', 'initials', 'hidden');
    end if;

    if not exists (select 1 from pg_type where typname = 'attempt_status' and typnamespace = 'public'::regnamespace) then
        create type public.attempt_status as enum ('in_progress', 'submitted', 'auto_submitted', 'forfeited');
    end if;
end $$;

-- ---------------------------------------------------------------------------
-- Shared updated_at trigger helper
-- ---------------------------------------------------------------------------

-- Internal trigger function: updates NEW.updated_at to the server UTC clock on row update.
-- Not called directly by clients.
create or replace function public.set_updated_at()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
    new.updated_at = now();
    return new;
end;
$$;

-- ---------------------------------------------------------------------------
-- Tables
-- ---------------------------------------------------------------------------

create table if not exists public.profiles (
    id uuid primary key references auth.users(id) on delete cascade,
    role public.user_role not null default 'student',
    status public.account_status not null default 'incomplete',
    name text check (name is null or char_length(btrim(name)) between 1 and 120),
    email text check (email is null or char_length(btrim(email)) between 1 and 254),
    branch text check (branch is null or char_length(btrim(branch)) between 1 and 80),
    year smallint check (year is null or year between 1 and 6),
    section text check (section is null or char_length(btrim(section)) between 1 and 20),
    college_roll text unique check (college_roll is null or char_length(btrim(college_roll)) between 1 and 40),
    department text check (department is null or char_length(btrim(department)) between 1 and 120),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

-- Enforce case-insensitive uniqueness on trimmed college_roll when set.
create unique index if not exists profiles_college_roll_lower_uidx
    on public.profiles (lower(btrim(college_roll)))
    where college_roll is not null;

create index if not exists profiles_role_status_idx
    on public.profiles (role, status);

create table if not exists public.subjects (
    id uuid primary key default gen_random_uuid(),
    branch text not null check (char_length(btrim(branch)) between 1 and 80),
    year smallint not null check (year between 1 and 6),
    semester smallint not null check (semester between 1 and 12),
    name text not null check (char_length(btrim(name)) between 1 and 120),
    created_by uuid not null references public.profiles(id) on delete restrict,
    archived boolean not null default false,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create index if not exists subjects_branch_year_sem_idx
    on public.subjects (branch, year, semester)
    where archived = false;

create index if not exists subjects_updated_at_idx
    on public.subjects (updated_at);

create table if not exists public.units (
    id uuid primary key default gen_random_uuid(),
    subject_id uuid not null references public.subjects(id) on delete cascade,
    name text not null check (char_length(btrim(name)) between 1 and 120),
    position integer not null default 0 check (position >= 0),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create index if not exists units_subject_pos_idx
    on public.units (subject_id, position);

create index if not exists units_updated_at_idx
    on public.units (updated_at);

create table if not exists public.quiz_questions (
    id uuid primary key default gen_random_uuid(),
    subject_id uuid not null references public.subjects(id) on delete cascade,
    unit_id uuid references public.units(id) on delete set null,
    body text not null check (char_length(btrim(body)) between 1 and 4000),
    image_url text check (image_url is null or char_length(btrim(image_url)) between 1 and 1000),
    type public.question_type not null default 'single',
    time_limit_sec integer check (time_limit_sec is null or time_limit_sec between 5 and 3600),
    lock_option_order boolean not null default false,
    created_by uuid not null references public.profiles(id) on delete restrict,
    removed boolean not null default false,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create index if not exists quiz_questions_subject_unit_idx
    on public.quiz_questions (subject_id, unit_id)
    where removed = false;

create index if not exists quiz_questions_created_by_idx
    on public.quiz_questions (created_by);

create index if not exists quiz_questions_updated_at_idx
    on public.quiz_questions (updated_at);

create table if not exists public.quiz_options (
    id uuid primary key default gen_random_uuid(),
    question_id uuid not null references public.quiz_questions(id) on delete cascade,
    body text check (body is null or char_length(btrim(body)) <= 1000),
    image_url text check (image_url is null or char_length(btrim(image_url)) <= 1000),
    position smallint not null check (position >= 0 and position < 10),
    constraint quiz_options_body_or_image_chk check (
        (body is not null and char_length(btrim(body)) > 0)
        or (image_url is not null and char_length(btrim(image_url)) > 0)
    ),
    constraint quiz_options_question_position_uniq unique (question_id, position)
);

create index if not exists quiz_options_question_idx
    on public.quiz_options (question_id, position);

create table if not exists public.quiz_answer_keys (
    question_id uuid primary key references public.quiz_questions(id) on delete cascade,
    correct_option_ids uuid[] not null check (cardinality(correct_option_ids) >= 1),
    explanation text check (explanation is null or char_length(btrim(explanation)) <= 4000),
    updated_at timestamptz not null default now()
);

create table if not exists public.quizzes (
    id uuid primary key default gen_random_uuid(),
    title text not null check (char_length(btrim(title)) between 1 and 200),
    subject_id uuid not null references public.subjects(id) on delete restrict,
    unit_id uuid references public.units(id) on delete set null,
    kind public.quiz_kind not null,
    default_time_per_question_sec integer check (
        default_time_per_question_sec is null
        or default_time_per_question_sec between 5 and 3600
    ),
    total_time_sec integer check (
        total_time_sec is null
        or total_time_sec between 10 and 14400
    ),
    shuffle_questions boolean not null default false,
    shuffle_options boolean not null default false,
    max_violations integer check (max_violations is null or max_violations between 1 and 50),
    max_attempts integer check (max_attempts is null or max_attempts >= 1),
    starts_at timestamptz,
    ends_at timestamptz,
    grace_minutes integer not null default 5 check (grace_minutes between 0 and 120),
    leaderboard_visibility public.leaderboard_visibility not null default 'names',
    status public.quiz_status not null default 'draft',
    created_by uuid not null references public.profiles(id) on delete restrict,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    constraint quizzes_live_schedule_chk check (
        (kind = 'open' and starts_at is null and ends_at is null)
        or (
            kind = 'live'
            and starts_at is not null
            and ends_at is not null
            and ends_at > starts_at
            and total_time_sec is not null
        )
    )
);

create index if not exists quizzes_subject_status_idx
    on public.quizzes (subject_id, status, kind);

create index if not exists quizzes_created_by_idx
    on public.quizzes (created_by);

create index if not exists quizzes_updated_at_idx
    on public.quizzes (updated_at);

create table if not exists public.quiz_quiz_questions (
    quiz_id uuid not null references public.quizzes(id) on delete cascade,
    question_id uuid not null references public.quiz_questions(id) on delete restrict,
    position integer not null check (position >= 0),
    primary key (quiz_id, question_id),
    constraint quiz_quiz_questions_pos_uniq unique (quiz_id, position)
);

create index if not exists quiz_quiz_questions_question_idx
    on public.quiz_quiz_questions (question_id);

create table if not exists public.quiz_attempts (
    id uuid primary key default gen_random_uuid(),
    quiz_id uuid not null references public.quizzes(id) on delete cascade,
    user_id uuid not null references public.profiles(id) on delete cascade,
    started_at timestamptz not null default now(),
    submitted_at timestamptz,
    score integer check (score is null or score >= 0),
    total integer not null check (total >= 0),
    time_taken_sec integer check (time_taken_sec is null or time_taken_sec >= 0),
    violations integer not null default 0 check (violations >= 0),
    counts_for_leaderboard boolean not null default false,
    is_replay boolean not null default false,
    status public.attempt_status not null default 'in_progress',
    updated_at timestamptz not null default now()
);

-- At most one in_progress attempt per (quiz_id, user_id) at a time.
create unique index if not exists quiz_attempts_one_in_progress_uidx
    on public.quiz_attempts (quiz_id, user_id)
    where status = 'in_progress';

create index if not exists quiz_attempts_user_quiz_idx
    on public.quiz_attempts (user_id, quiz_id, started_at desc);

create index if not exists quiz_attempts_leaderboard_idx
    on public.quiz_attempts (quiz_id, score desc, time_taken_sec asc)
    where counts_for_leaderboard = true and is_replay = false;

create index if not exists quiz_attempts_updated_at_idx
    on public.quiz_attempts (updated_at);

create table if not exists public.quiz_attempt_questions (
    attempt_id uuid not null references public.quiz_attempts(id) on delete cascade,
    question_id uuid not null references public.quiz_questions(id) on delete restrict,
    position integer not null check (position >= 0),
    option_order uuid[] not null check (cardinality(option_order) >= 2),
    shown_at timestamptz,
    selected_option_ids uuid[] not null default '{}',
    is_correct boolean,
    primary key (attempt_id, question_id),
    constraint quiz_attempt_questions_pos_uniq unique (attempt_id, position)
);

create index if not exists quiz_attempt_questions_attempt_pos_idx
    on public.quiz_attempt_questions (attempt_id, position);

-- ---------------------------------------------------------------------------
-- updated_at triggers
-- ---------------------------------------------------------------------------

drop trigger if exists set_profiles_updated_at on public.profiles;
create trigger set_profiles_updated_at
    before update on public.profiles
    for each row execute function public.set_updated_at();

drop trigger if exists set_subjects_updated_at on public.subjects;
create trigger set_subjects_updated_at
    before update on public.subjects
    for each row execute function public.set_updated_at();

drop trigger if exists set_units_updated_at on public.units;
create trigger set_units_updated_at
    before update on public.units
    for each row execute function public.set_updated_at();

drop trigger if exists set_quiz_questions_updated_at on public.quiz_questions;
create trigger set_quiz_questions_updated_at
    before update on public.quiz_questions
    for each row execute function public.set_updated_at();

drop trigger if exists set_quiz_answer_keys_updated_at on public.quiz_answer_keys;
create trigger set_quiz_answer_keys_updated_at
    before update on public.quiz_answer_keys
    for each row execute function public.set_updated_at();

drop trigger if exists set_quizzes_updated_at on public.quizzes;
create trigger set_quizzes_updated_at
    before update on public.quizzes
    for each row execute function public.set_updated_at();

drop trigger if exists set_quiz_attempts_updated_at on public.quiz_attempts;
create trigger set_quiz_attempts_updated_at
    before update on public.quiz_attempts
    for each row execute function public.set_updated_at();
