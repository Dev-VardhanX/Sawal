-- Migration: 20261206000003_rls_policies.sql
-- Concern: Private role/status helper functions (recursion-safe) and Row-Level
--          Security policies for every table.

grant usage on schema private to authenticated;

-- ---------------------------------------------------------------------------
-- Private RLS helper functions
-- ---------------------------------------------------------------------------

-- Helper: returns true when the signed-in caller has status = 'active'.
-- Caller: RLS policies only (invoked via authenticated role).
-- Why: avoids recursive RLS evaluation on public.profiles.
create or replace function private.is_active_user()
returns boolean
language sql
security definer
stable
set search_path = ''
as $$
    select exists (
        select 1
        from public.profiles p
        where p.id = auth.uid()
          and p.status = 'active'
    );
$$;

-- Helper: returns true when the signed-in caller is an active faculty member.
-- Caller: RLS policies only.
-- Why: pending/rejected faculty and students must not gain faculty privileges.
create or replace function private.is_active_faculty()
returns boolean
language sql
security definer
stable
set search_path = ''
as $$
    select exists (
        select 1
        from public.profiles p
        where p.id = auth.uid()
          and p.role = 'faculty'
          and p.status = 'active'
    );
$$;

-- Helper: returns true when the signed-in caller is an active admin.
-- Caller: RLS policies only.
-- Why: restricts cross-user and content moderation powers to active admins.
create or replace function private.is_active_admin()
returns boolean
language sql
security definer
stable
set search_path = ''
as $$
    select exists (
        select 1
        from public.profiles p
        where p.id = auth.uid()
          and p.role = 'admin'
          and p.status = 'active'
    );
$$;

revoke all on function private.is_active_user() from public, anon;
revoke all on function private.is_active_faculty() from public, anon;
revoke all on function private.is_active_admin() from public, anon;
grant execute on function private.is_active_user() to authenticated;
grant execute on function private.is_active_faculty() to authenticated;
grant execute on function private.is_active_admin() to authenticated;

-- ---------------------------------------------------------------------------
-- Enable RLS on every table
-- ---------------------------------------------------------------------------

alter table public.profiles enable row level security;
alter table public.subjects enable row level security;
alter table public.units enable row level security;
alter table public.quiz_questions enable row level security;
alter table public.quiz_options enable row level security;
alter table public.quiz_answer_keys enable row level security;
alter table public.quizzes enable row level security;
alter table public.quiz_quiz_questions enable row level security;
alter table public.quiz_attempts enable row level security;
alter table public.quiz_attempt_questions enable row level security;

-- ---------------------------------------------------------------------------
-- profiles policies
-- ---------------------------------------------------------------------------

-- Policy: profiles_select_own_or_admin
-- Who: signed-in user (own row) or active admin (all rows).
-- Why: users view their own onboarding/role state; admins manage approvals and roles.
--      All writes to profiles go through security definer RPCs only.
create policy profiles_select_own_or_admin
    on public.profiles
    for select
    to authenticated
    using (
        id = auth.uid()
        or private.is_active_admin()
    );

-- ---------------------------------------------------------------------------
-- subjects policies
-- ---------------------------------------------------------------------------

-- Policy: subjects_select_active
-- Who: active users (non-archived subjects), active faculty and active admins (all subjects).
-- Why: students browse active subjects; faculty/admins can also inspect archived ones.
create policy subjects_select_active
    on public.subjects
    for select
    to authenticated
    using (
        (private.is_active_user() and archived = false)
        or private.is_active_faculty()
        or private.is_active_admin()
    );

-- Policy: subjects_insert_faculty_or_admin
-- Who: active faculty or active admin (must set created_by = auth.uid()).
-- Why: pending faculty and students cannot create subjects.
create policy subjects_insert_faculty_or_admin
    on public.subjects
    for insert
    to authenticated
    with check (
        (private.is_active_faculty() or private.is_active_admin())
        and created_by = auth.uid()
    );

-- Policy: subjects_update_owner_or_admin
-- Who: subject creator (if active faculty) or active admin.
-- Why: faculty edit their own subjects; admins can rename, merge, or archive any.
create policy subjects_update_owner_or_admin
    on public.subjects
    for update
    to authenticated
    using (
        private.is_active_admin()
        or (private.is_active_faculty() and created_by = auth.uid())
    )
    with check (
        private.is_active_admin()
        or (private.is_active_faculty() and created_by = auth.uid())
    );

-- Policy: subjects_delete_admin_only
-- Who: active admin.
-- Why: prevent faculty from deleting shared subjects that hold other faculty's questions.
create policy subjects_delete_admin_only
    on public.subjects
    for delete
    to authenticated
    using (private.is_active_admin());

-- ---------------------------------------------------------------------------
-- units policies
-- ---------------------------------------------------------------------------

-- Policy: units_select_active
-- Who: active users (for non-archived subjects), active faculty and active admins.
-- Why: matches visibility of the parent subject.
create policy units_select_active
    on public.units
    for select
    to authenticated
    using (
        private.is_active_admin()
        or private.is_active_faculty()
        or (
            private.is_active_user()
            and exists (
                select 1
                from public.subjects s
                where s.id = units.subject_id
                  and s.archived = false
            )
        )
    );

-- Policy: units_insert_faculty_or_admin
-- Who: active faculty or active admin.
-- Why: shared subject bank lets any active faculty add units to non-archived subjects.
create policy units_insert_faculty_or_admin
    on public.units
    for insert
    to authenticated
    with check (
        private.is_active_admin()
        or (
            private.is_active_faculty()
            and exists (
                select 1
                from public.subjects s
                where s.id = units.subject_id
                  and s.archived = false
            )
        )
    );

-- Policy: units_update_faculty_or_admin
-- Who: active faculty or active admin.
-- Why: active faculty and admins organize units within subjects.
create policy units_update_faculty_or_admin
    on public.units
    for update
    to authenticated
    using (private.is_active_faculty() or private.is_active_admin())
    with check (private.is_active_faculty() or private.is_active_admin());

-- Policy: units_delete_admin_only
-- Who: active admin.
-- Why: deleting units affects shared questions; restrict hard deletion to admins.
create policy units_delete_admin_only
    on public.units
    for delete
    to authenticated
    using (private.is_active_admin());

-- ---------------------------------------------------------------------------
-- quiz_questions policies
-- ---------------------------------------------------------------------------

-- Policy: quiz_questions_select_non_removed_or_admin
-- Who: active users see removed = false; active faculty also see their own removed
--      questions (needed for soft-delete RLS visibility); active admins see all.
-- Why: students and other faculty must not read removed questions; question authors
--      and admins retain visibility for soft-delete updates and auditing.
create policy quiz_questions_select_non_removed_or_admin
    on public.quiz_questions
    for select
    to authenticated
    using (
        private.is_active_admin()
        or (private.is_active_user() and removed = false)
        or (private.is_active_faculty() and created_by = auth.uid())
    );

-- Policy: quiz_questions_update_owner_or_admin
-- Who: active faculty (own questions only) or active admin (any question).
-- Why: allows soft-removing own questions directly; atomic edits go through update_question().
--      Direct INSERT/DELETE are blocked so questions always have options and answer keys.
create policy quiz_questions_update_owner_or_admin
    on public.quiz_questions
    for update
    to authenticated
    using (
        private.is_active_admin()
        or (private.is_active_faculty() and created_by = auth.uid())
    )
    with check (
        private.is_active_admin()
        or (private.is_active_faculty() and created_by = auth.uid())
    );

-- ---------------------------------------------------------------------------
-- quiz_options policies
-- ---------------------------------------------------------------------------

-- Policy: quiz_options_select_visible_questions
-- Who: active users for non-removed questions; active admins for all.
-- Why: hides options belonging to removed questions; writes go through create/update_question().
create policy quiz_options_select_visible_questions
    on public.quiz_options
    for select
    to authenticated
    using (
        private.is_active_admin()
        or (
            private.is_active_user()
            and exists (
                select 1
                from public.quiz_questions q
                where q.id = quiz_options.question_id
                  and q.removed = false
            )
        )
    );

-- ---------------------------------------------------------------------------
-- quiz_answer_keys policies
-- ---------------------------------------------------------------------------

-- Policy: quiz_answer_keys_select_owner_faculty_or_admin
-- Who: active admin, or active faculty who authored the question.
-- Why: students must NEVER read quiz_answer_keys directly; answers are revealed only
--      via check_answer() under open/ended-live rules.
create policy quiz_answer_keys_select_owner_faculty_or_admin
    on public.quiz_answer_keys
    for select
    to authenticated
    using (
        private.is_active_admin()
        or (
            private.is_active_faculty()
            and exists (
                select 1
                from public.quiz_questions q
                where q.id = quiz_answer_keys.question_id
                  and q.created_by = auth.uid()
            )
        )
    );

-- ---------------------------------------------------------------------------
-- quizzes policies
-- ---------------------------------------------------------------------------

-- Policy: quizzes_select_published_or_owner_or_admin
-- Who: active users (published quizzes), active faculty (own quizzes), active admin (all).
-- Why: students only see published quizzes; faculty manage their own drafts/archived quizzes.
create policy quizzes_select_published_or_owner_or_admin
    on public.quizzes
    for select
    to authenticated
    using (
        private.is_active_admin()
        or (private.is_active_user() and status = 'published')
        or (private.is_active_faculty() and created_by = auth.uid())
    );

-- Policy: quizzes_insert_faculty_or_admin
-- Who: active faculty or active admin (must set created_by = auth.uid()).
-- Why: prevents pending faculty and students from creating quizzes.
create policy quizzes_insert_faculty_or_admin
    on public.quizzes
    for insert
    to authenticated
    with check (
        (private.is_active_faculty() or private.is_active_admin())
        and created_by = auth.uid()
    );

-- Policy: quizzes_update_owner_or_admin
-- Who: quiz creator (if active faculty) or active admin.
-- Why: faculty edit only their own quizzes; admins moderate any quiz.
create policy quizzes_update_owner_or_admin
    on public.quizzes
    for update
    to authenticated
    using (
        private.is_active_admin()
        or (private.is_active_faculty() and created_by = auth.uid())
    )
    with check (
        private.is_active_admin()
        or (private.is_active_faculty() and created_by = auth.uid())
    );

-- Policy: quizzes_delete_owner_draft_or_admin
-- Who: active admin, or active faculty on their own draft quizzes.
-- Why: published/archived quizzes with student attempts should be archived, not deleted.
create policy quizzes_delete_owner_draft_or_admin
    on public.quizzes
    for delete
    to authenticated
    using (
        private.is_active_admin()
        or (private.is_active_faculty() and created_by = auth.uid() and status = 'draft')
    );

-- ---------------------------------------------------------------------------
-- quiz_quiz_questions policies
-- ---------------------------------------------------------------------------

-- Policy: quiz_quiz_questions_select_visible
-- Who: active users on published quizzes (non-removed questions), quiz owner faculty, or admin.
-- Why: exposes quiz-question mapping matching parent quiz and question visibility.
create policy quiz_quiz_questions_select_visible
    on public.quiz_quiz_questions
    for select
    to authenticated
    using (
        private.is_active_admin()
        or (
            private.is_active_faculty()
            and exists (
                select 1
                from public.quizzes qz
                where qz.id = quiz_quiz_questions.quiz_id
                  and qz.created_by = auth.uid()
            )
        )
        or (
            private.is_active_user()
            and exists (
                select 1
                from public.quizzes qz
                join public.quiz_questions q on q.id = quiz_quiz_questions.question_id
                where qz.id = quiz_quiz_questions.quiz_id
                  and qz.status = 'published'
                  and q.removed = false
            )
        )
    );

-- Policy: quiz_quiz_questions_insert_owner_or_admin
-- Who: active admin, or active faculty who owns the target quiz (non-removed questions only).
-- Why: any active faculty can pick non-removed questions from the shared bank into their own quiz.
create policy quiz_quiz_questions_insert_owner_or_admin
    on public.quiz_quiz_questions
    for insert
    to authenticated
    with check (
        private.is_active_admin()
        or (
            private.is_active_faculty()
            and exists (
                select 1
                from public.quizzes qz
                where qz.id = quiz_quiz_questions.quiz_id
                  and qz.created_by = auth.uid()
            )
            and exists (
                select 1
                from public.quiz_questions q
                where q.id = quiz_quiz_questions.question_id
                  and q.removed = false
            )
        )
    );

-- Policy: quiz_quiz_questions_update_owner_or_admin
-- Who: active admin, or active faculty who owns the quiz.
-- Why: allows reordering questions inside own quizzes.
create policy quiz_quiz_questions_update_owner_or_admin
    on public.quiz_quiz_questions
    for update
    to authenticated
    using (
        private.is_active_admin()
        or (
            private.is_active_faculty()
            and exists (
                select 1
                from public.quizzes qz
                where qz.id = quiz_quiz_questions.quiz_id
                  and qz.created_by = auth.uid()
            )
        )
    )
    with check (
        private.is_active_admin()
        or (
            private.is_active_faculty()
            and exists (
                select 1
                from public.quizzes qz
                where qz.id = quiz_quiz_questions.quiz_id
                  and qz.created_by = auth.uid()
            )
        )
    );

-- Policy: quiz_quiz_questions_delete_owner_or_admin
-- Who: active admin, or active faculty who owns the quiz.
-- Why: allows removing a question link from own quizzes.
create policy quiz_quiz_questions_delete_owner_or_admin
    on public.quiz_quiz_questions
    for delete
    to authenticated
    using (
        private.is_active_admin()
        or (
            private.is_active_faculty()
            and exists (
                select 1
                from public.quizzes qz
                where qz.id = quiz_quiz_questions.quiz_id
                  and qz.created_by = auth.uid()
            )
        )
    );

-- ---------------------------------------------------------------------------
-- quiz_attempts policies
-- ---------------------------------------------------------------------------

-- Policy: quiz_attempts_select_owner_faculty_or_admin
-- Who: attempt owner, quiz-owning active faculty, or active admin.
-- Why: students cannot read other students' attempts; all writes are blocked and
--      handled exclusively by security definer RPC functions.
create policy quiz_attempts_select_owner_faculty_or_admin
    on public.quiz_attempts
    for select
    to authenticated
    using (
        user_id = auth.uid()
        or private.is_active_admin()
        or (
            private.is_active_faculty()
            and exists (
                select 1
                from public.quizzes qz
                where qz.id = quiz_attempts.quiz_id
                  and qz.created_by = auth.uid()
            )
        )
    );

-- ---------------------------------------------------------------------------
-- quiz_attempt_questions policies
-- ---------------------------------------------------------------------------

-- Policy: quiz_attempt_questions_select_owner_faculty_or_admin
-- Who: attempt owner, quiz-owning active faculty, or active admin.
-- Why: students see only their own saved attempt questions/order; direct writes blocked.
create policy quiz_attempt_questions_select_owner_faculty_or_admin
    on public.quiz_attempt_questions
    for select
    to authenticated
    using (
        private.is_active_admin()
        or exists (
            select 1
            from public.quiz_attempts a
            where a.id = quiz_attempt_questions.attempt_id
              and a.user_id = auth.uid()
        )
        or (
            private.is_active_faculty()
            and exists (
                select 1
                from public.quiz_attempts a
                join public.quizzes qz on qz.id = a.quiz_id
                where a.id = quiz_attempt_questions.attempt_id
                  and qz.created_by = auth.uid()
            )
        )
    );
