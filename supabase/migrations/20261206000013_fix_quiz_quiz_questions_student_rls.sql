-- Migration: 20261206000013_fix_quiz_quiz_questions_student_rls.sql
-- Concern: Fix student question_count showing 0 after 20261206000012 tightened
--          direct SELECT on quiz_questions to staff-only.

-- Helper: returns true when a bank question exists and is not removed.
-- Caller: RLS policies only (invoked via authenticated role).
-- Why: quiz_questions is staff-only; quiz_quiz_questions_select_visible needs to
--      check removed = false without requiring invoker SELECT on quiz_questions.
create or replace function private.is_question_active(p_question_id uuid)
returns boolean
language sql
security definer
stable
set search_path = ''
as $$
    select exists (
        select 1
        from public.quiz_questions q
        where q.id = p_question_id
          and q.removed = false
    );
$$;

revoke all on function private.is_question_active(uuid) from public, anon;
grant execute on function private.is_question_active(uuid) to authenticated;

drop policy if exists quiz_quiz_questions_select_visible on public.quiz_quiz_questions;
-- Policy: quiz_quiz_questions_select_visible
-- Who: active users on published quizzes (non-removed questions), quiz owner faculty, or admin.
-- Why: exposes quiz-question mapping matching parent quiz visibility so students
--      see accurate question counts while keeping quiz_questions content staff-only.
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
            and private.is_question_active(quiz_quiz_questions.question_id)
            and exists (
                select 1
                from public.quizzes qz
                where qz.id = quiz_quiz_questions.quiz_id
                  and qz.status = 'published'
            )
        )
    );
