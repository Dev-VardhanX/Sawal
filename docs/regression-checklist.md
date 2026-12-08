# Sawal Manual Regression Checklist (Step 14 — Neo-Brutalist Restyle)

Executed on `perf_avd` (`320x640`, Android 16) against the local Docker Supabase stack (`http://10.0.2.2:54321`) across light mode, dark mode, and `font_scale = 2.0`.

| Area | Check | Result |
| --- | --- | --- |
| **Splash & Launcher** | Adaptive launcher icon and splash screen render `#A3E635` lime with bold `#0A0A0C` `"S."` glyph in light and dark modes | Pass |
| **Auth & Sign-In** | Sign-in screen renders opaque `SawalCard`, `2.5dp` borders, `hardShadow`, inline error card, and full-width buttons in light, dark, and `2.0x` font scale | Pass |
| **Student 4-Tab Shell** | `Home`, `Browse`, `History`, `Profile` tabs switch cleanly with lime active pill in light, dark, and `2.0x` font scale | Pass |
| **Student Quiz & Review** | Open quiz player matches `quiz-style.png` (segmented progress bar, purple/lime option cards, tactile press, `ConfirmDialog` leave modal, feedback banner), `OpenQuizResultScreen`, and `AttemptReviewScreen` in light and dark modes | Pass |
| **Faculty 4-Tab Shell** | `Home`, `Subjects`, `Quizzes`, `Profile` tabs, `SubjectDetailScreen` (`Units`/`Quizzes` neo tab row), and `QuizResultsScreen` (2-up KPI grid + 5-bucket neo score distribution + stacked export buttons) render cleanly | Pass |
| **Admin 4-Tab Shell** | `Approvals`, `Subjects` (filter chips + `SawalSwitch` + `SawalFab`), `Quizzes`, `Profile` tabs render cleanly in light, dark, and `2.0x` font scale | Pass |
| **Profile & Motion Toggle** | `Profile` tab shows read-only identity fields, `Privacy and data`, `"Animations and haptics"` `SawalSwitch` toggle (`sawal_motion_prefs`), and `Sign out` | Pass |
| **Frame Timing (`gfxinfo`)** | List/tab scroll flow: `69` total frames, `19` janky (`27.54%`), p50 `30ms`, p90 `117ms`, p95 `200ms`, p99 `300ms`; Quiz flow: `43` total frames, `16` janky (`37.21%`), p50 `27ms`, p90 `133ms`, p95 `200ms`, p99 `300ms` (measured on software-rendered `perf_avd`) | Recorded |
