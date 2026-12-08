# Sawal Manual Regression Checklist (Step 13 — UX/UI Overhaul)

Executed on `perf_avd` (`320x640`, Android 16) against the local Docker Supabase stack (`http://10.0.2.2:54321`) across light mode, dark mode, and `font_scale = 2.0`.

| Area | Check | Result |
| --- | --- | --- |
| **Auth & Onboarding** | Sign-in screen renders Google + Email/Password with full-width buttons in light, dark, and `2.0x` font scale | Pass |
| **Auth & Onboarding** | Incomplete user lands directly on Student profile onboarding with `"I'm a faculty member"` link (no RoleChoice screen) | Pass |
| **Auth & Onboarding** | Faculty request form renders cleanly in light and dark mode; pending user sees Pending screen (`Check status`, `Sign out`) | Pass |
| **Student 4-Tab Shell** | `Home`, `Browse`, `History`, `Profile` tabs switch cleanly; Home shows upcoming/live quizzes and quick stats in light, dark, and `2.0x` font scale | Pass |
| **Student Quiz & Recreation** | Open quiz player preserves question, selection, and leave dialog across dark-mode activity recreation | Pass |
| **Student Live Quiz** | Live quiz player preserves `Question 1 of 1` and `Warnings: 0 / 3` across dark-mode recreation (0 focus-loss violation) | Pass |
| **Faculty 4-Tab Shell** | `Home`, `Subjects`, `Quizzes`, `Profile` tabs switch cleanly; SubjectDetail (`Units`/`Quizzes`), UnitQuestions, Import sheet, QuizBuilder, and QuizResults render cleanly | Pass |
| **Faculty Question Form** | Typed text (`Draft_question_test`) in `Add question` survives dark-mode activity recreation | Pass |
| **Admin 4-Tab Shell** | `Approvals` (with pending badge `1`), `Subjects`, `Quizzes`, `Profile` tabs switch cleanly; header refresh icon and Approve/Reject cards render cleanly in light, dark, and `2.0x` font scale | Pass |
| **Profile & Privacy** | `Profile` tab shows read-only identity fields, `Privacy and data` screen, and `Sign out` confirmation dialog for all roles | Pass |
