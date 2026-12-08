# System design: college quiz app

Version 2, 5 December 2026. This is the source of truth for architecture, data,
server functions, and flows. If code and this doc disagree, ask the developer.

## 1. Goals and limits

- Students take quizzes. Faculty create subjects, questions, and quizzes inside
  the app. Admins approve faculty and manage content.
- Two quiz kinds: **live** (scheduled window, timed, one ranked attempt) and
  **open** (any time, untimed, unlimited, never ranked).
- Android only. No web portal. No offline mode (caching is only for speed).
- All tools must be free. Keep within the Supabase free plan: about 500 MB
  database, 1 GB file storage, 5 GB monthly bandwidth, 200 concurrent realtime
  connections, and the project pauses after a week of inactivity.
- No ERP data or login. Sign-in is Google or email through Supabase Auth.

## 2. Architecture

```
Android app (Kotlin, Compose)
  ui  ->  domain  ->  data
                        |-- Room (speed cache only)
                        |-- supabase-kt  --->  Supabase
                                                 |-- Auth (Google, email)
                                                 |-- Postgres (tables + RLS + SQL functions)
                                                 |-- Storage (question images)
```

- The server decides everything that matters: roles, grading, timers, attempt
  limits, leaderboard eligibility, and when answers may be shown.
- The app is a display and input layer. It never computes a score or a rank.
- Server logic is SQL functions called through RPC. There are no custom servers
  and no Edge Functions in v1 (an Edge Function is only needed later for AI
  import).

## 3. Roles and account states

| Role | How it is obtained | Can do |
|---|---|---|
| student | default after choosing Student and completing the profile | take quizzes, see own results |
| faculty | choose Faculty at signup, then an admin approves | create subjects, questions, quizzes; see results |
| admin | set manually in the dashboard (developer, HOD) | everything, plus approve faculty, remove content, fix profiles, change roles |

`profiles.status`: `incomplete` (new account before onboarding), `pending` (faculty waiting for approval), `active`,
`rejected`. A faculty account with status other than `active` has no faculty
powers. Students are `active` once the profile is complete.

## 4. Data model

```
profiles(id = auth.users.id, role, status, name, email, branch, year, section,
         college_roll unique, department, created_at)
subjects(id, branch, year, semester, name, created_by, archived)
units(id, subject_id, name, position)
quiz_questions(id, subject_id, unit_id, body, image_url, type, time_limit_sec,
               lock_option_order, created_by, removed, updated_at)
quiz_options(id, question_id, body, image_url, position)
quiz_answer_keys(question_id, correct_option_ids, explanation)  -- hidden from students
quizzes(id, title, subject_id, unit_id, kind [live|open],
        default_time_per_question_sec, total_time_sec,
        shuffle_questions, shuffle_options, max_violations, max_attempts,
        starts_at, ends_at, grace_minutes default 5,
        leaderboard_visibility [names|initials|hidden], status, created_by)
quiz_quiz_questions(quiz_id, question_id, position)
quiz_attempts(id, quiz_id, user_id, started_at, submitted_at, score, total,
              time_taken_sec, violations, last_violation_at, current_position,
              counts_for_leaderboard, is_replay, status)
quiz_attempt_questions(attempt_id, question_id, position, option_order,
                       shown_at, selected_option_ids, is_correct)
```

Notes:
- `type` starts as `single` (one correct option). `multi` and `truefalse` come
  later; keep the column and the array-typed keys so no migration is needed.
- `option_order` is a uuid array saved per attempt, so a resumed attempt shows
  the same order.
- `quizzes.status`: `draft`, `published`, `archived`.
- `quiz_attempts.status`: `in_progress`, `submitted`, `auto_submitted`,
  `forfeited`.
- One shared question bank per subject: any active faculty member can use any
  non-removed question of a subject in a quiz. A faculty member edits only their
  own questions; admins edit or remove any.
- `profiles.year` is `smallint` in `1..4`.
- `subjects.semester` is `smallint` in `1..8`, and `subjects.year` is derived
  from semester via `year = (semester + 1) / 2` (`subjects_year_matches_semester_chk`).
- `subjects.branch` is trimmed and whitespace-collapsed on write; active subjects
  are unique on `(lower(branch), semester, lower(name))` where `archived = false`;
  `units` are unique on `(subject_id, lower(name))`.
- `quiz_questions.body` may be `null` when `image_url` is set (image-only question);
  `quiz_questions.time_limit_sec` is `5..600` seconds; `quiz_answer_keys.explanation`
  is at most `1000` characters.
- Both `quiz_questions.image_url` and `quiz_options.image_url` store only the
  relative Storage object path (`{user_id}/{uuid}.{ext}`) inside bucket
  `question-images`, never a full URL, so dev and prod environments can differ.
- Add `updated_at` to tables the app caches, so the app can refresh only what
  changed.

## 5. Security model

- RLS is enabled on every table.
- Every new table needs RLS and explicit least-privilege GRANTs in the same
  migration, because Supabase no longer auto-grants to API roles. Never GRANT
  ALL. `anon` gets nothing unless the data is public.
- **Students** can: read their own profile; read subjects and units; read
  published quizzes, quiz question counts (`quiz_quiz_questions`), and their own
  attempts. Students read question text and options ONLY through security-definer
  RPCs (`start_attempt`, `get_attempt_review`), never by querying `quiz_questions`
  or `quiz_options` directly. They can NOT read `quiz_answer_keys`, other
  students' attempts, or write attempts directly.
- **Faculty** (status `active`) can: create subjects and units, create and edit
  their own questions (via `create_question`, `update_question`, and `remove_question`
  — direct `UPDATE` on `quiz_questions` is revoked), upload images to their own
  `{user_id}/` prefix in `question-images`, create and edit their own quizzes (via
  `create_quiz`, `update_quiz`, `set_quiz_status`, and `delete_quiz` — direct
  `INSERT`/`UPDATE`/`DELETE` on `quizzes` and `quiz_quiz_questions` are revoked),
  and read results of their own quizzes.
- **Admin** can do everything faculty can, across all content, plus the admin
  functions below.
- Identity fields on `profiles` (name, branch, year, section, college_roll) can
  be set once by the student through `complete_profile`. After that only an
  admin can change them.
- Answers and explanations for a live quiz are released only after `ends_at + 30 seconds`
  (the same submit grace period), never earlier, regardless of caller role.
- Every data-changing function is `security definer`, sets a safe `search_path`,
  checks role and status inside, and is revoked from `public` and `anon`.
- Internal RLS helpers, the `auth.users` signup trigger, and shared
  grading/serialization helpers live in a `private` schema (not exposed by
  PostgREST).

## 6. Server functions (RPC)

| Function | Caller | What it does |
|---|---|---|
| `complete_profile(name, branch, year, section, college_roll)` | student | Sets identity fields once. Fails if college_roll is already used. |
| `request_faculty(name, department)` | any signed-in user | Sets role faculty, status pending. |
| `review_faculty(user_id, approve)` | admin | Sets status active or rejected. |
| `set_role(user_id, role)` | admin | Changes a role. |
| `merge_subjects(source_id, target_id)` | admin | Atomically merges units (combining same-named units, appending distinct ones), questions, and quizzes from `source_id` into `target_id`, then deletes `source_id`. |
| `create_question(subject_id, unit_id, body, options, correct_indices, explanation, image_url, type, time_limit_sec, lock_option_order)` / `update_question(question_id, unit_id, body, options, correct_indices, explanation, image_url, type, time_limit_sec, lock_option_order)` | faculty, admin | Writes the question, its options (`jsonb` array), and its answer key (`correct_indices`) in one transaction. Validates option count and the correct option(s). `image_url` accepts relative storage paths only. |
| `remove_question(question_id)` | question owner, admin | Soft-deletes a question (`removed = true`). Faculty cannot remove questions belonging to a published quiz; admins can. Direct `UPDATE` on `quiz_questions` is revoked. |
| `create_quiz(title, subject_id, unit_id, shuffle_questions, shuffle_options, max_attempts, question_ids, kind, starts_at, ends_at, total_time_sec, default_time_per_question_sec, max_violations, grace_minutes, leaderboard_visibility)` / `update_quiz(quiz_id, ...)` | faculty (own), admin | Atomically creates or updates an `open` or `live` quiz and ordered `quiz_quiz_questions`. Live quizzes require future `starts_at`, `ends_at > starts_at`, a timing rule (`total_time_sec` and/or per-question time), `total_time_sec <= window`, `max_violations` 1..10 (default 3), and `grace_minutes` 0..30 (default 5); open quizzes forbid live fields. Schedule and question set lock once `starts_at` is reached or attempts exist; `title` and `leaderboard_visibility` remain editable. |
| `set_quiz_status(quiz_id, status)` | quiz owner, admin | Transitions status (`draft -> published` requires >= 1 active question, and for live quizzes locks once `starts_at` is reached or attempts exist; `archived` allowed any time; cannot revert to `draft`). |
| `delete_quiz(quiz_id)` | quiz owner, admin | Deletes a `draft` quiz only when zero attempts exist. |
| `get_server_time()` | active user | Returns server `now()` for display-only countdown synchronization. |
| `start_attempt(quiz_id)` | active user | See 7.1. Returns `server_now`, hard-stop `deadline`, `current_position`, per-question `time_limit_sec`, `shown_at`, saved answers, and ordered questions/options WITHOUT answers. Resumes an existing `in_progress` attempt. |
| `show_question(attempt_id, position)` | attempt owner | Forward-only live navigation: `position` must equal `current_position` or `current_position + 1` (skipping allowed, no going back). Stamps `shown_at` once and returns `server_now` and `question_deadline`. |
| `save_answer(attempt_id, question_id, selected_option_ids)` | attempt owner | Saves one answer. For live quizzes: accepts only the current question and rejects after per-question limit (+ 2s tolerance) or after attempt `deadline`. |
| `log_violation(attempt_id)` | attempt owner | Adds 1 to violations, records `last_violation_at`, auto-submits as `auto_submitted` at `max_violations`. Idempotent after finalization. |
| `submit_attempt(attempt_id, forfeit default false)` | attempt owner | Grades on the server (`submitted` or `forfeited`); rejects live attempts after `deadline + 30 seconds`. |
| `check_answer(attempt_id, question_id, option_id)` | attempt owner | Returns correct or wrong plus explanation for an `in_progress` attempt. Only for open quizzes or live replays after `ends_at + 30 seconds` (and blocked while question belongs to any live quiz not past `ends_at + 30 seconds`). |
| `get_attempt_review(attempt_id)` | attempt owner | Returns full ordered review after submission once unlocked (open immediately; live only after `ends_at + 30 seconds` for all roles); preserves removed questions. |
| `list_my_attempts(quiz_id default null)` | active user | Lists caller's attempts newest first with `can_review` aligned to `ends_at + 30 seconds` plus `counts_for_leaderboard`, `leaderboard_visibility`, `rank`, and `ranked_total` for share cards. |
| `get_leaderboard(quiz_id)` | active user | Top 50 ranked live attempts plus the caller's own row and true rank (even if outside top 50); respects `leaderboard_visibility` (`hidden` returns 0 rows). |
| `get_quiz_results(quiz_id)` | quiz owner, admin | One row per attempt (`kind`, `status`, `score` NULL if `in_progress`, `percentage`, `time_taken_sec`, `violations`, `counts_for_leaderboard`, and `rank` matching `get_leaderboard`); no selected options or answer keys. |
| `get_quiz_summary(quiz_id)` | quiz owner, admin | Attempt counts by status/flag, average/highest/lowest score among submitted ranked attempts (or submitted attempts for open quizzes), and 5 score distribution buckets (`0-19%`..`80-100%`). |
| `get_question_stats(quiz_id)` | quiz owner, admin | Per-question stats across submitted attempts in quiz order: `answered_count`, `correct_count`, `skipped_count`, `percent_correct`, and per-option pick counts without answer keys. |

## 7. Main flows

### 7.1 Starting an attempt (`start_attempt`)

1. Caller must be active. Quiz must be published.
2. If the caller already has an `in_progress` attempt for this quiz that is still
   within time, return it (same order, saved answers). This is how resume works.
3. **Live quiz:**
   - Inside `[starts_at, ends_at]`: allowed once as a normal attempt
     (`is_replay = false`).
   - `counts_for_leaderboard = true` only if `now() <= starts_at + grace_minutes`.
     Later joiners get a timed, unranked attempt.
   - After `ends_at`: creates a replay (`is_replay = true`): untimed, unranked.
4. **Open quiz:** always allowed (respect `max_attempts` if set). Never ranked.
5. Build the question order from `quiz_quiz_questions` (shuffle if
   `shuffle_questions`). Build each option order (shuffle if `shuffle_options`,
   unless the question has `lock_option_order`). Save both on
   `quiz_attempt_questions`.
6. Return questions and options WITHOUT answers.

### 7.2 Timers and navigation

- **Schedule & timing rule:** Live quizzes require `(starts_at, ends_at)` (`ends_at > starts_at`) and at least one timing rule: `total_time_sec` (at most the window length) and/or per-question timing (`question.time_limit_sec` or `default_time_per_question_sec`).
- **Hard-stop deadline:** A live attempt's deadline is `least(started_at + total_time_sec, ends_at)` (or `ends_at` when using per-question timing only). A late joiner gets less total time.
- **Forward-only navigation:** Live attempts are forward-only; students cannot navigate backward to prior questions. Skipping is allowed via `show_question(attempt_id, position)` (`position` must be `current_position` or `current_position + 1`), which stamps `shown_at` once when a question is first shown.
- **Time enforcement:** `save_answer` only accepts the current question and rejects after the question's time limit (+ 2 seconds of network tolerance) or after the attempt `deadline`. `submit_attempt` accepts submissions up to `deadline + 30 seconds` grace and rejects after. The Android client computes `ServerClock` offset (`server - device`) via `TimeSource` + `get_server_time()` and payload `server_now` solely for display countdowns.
- Replay and open attempts have no timer and allow free navigation.

### 7.3 Grading

`submit_attempt` compares `selected_option_ids` with
`quiz_answer_keys.correct_option_ids` on the server, sets `is_correct`, `score`,
`total`, `time_taken_sec`, `submitted_at`, and the status. The app only shows
what the server returns. Marking scheme in v1: 1 point per correct answer, no
negative marking.

### 7.4 Live quiz anti-cheat (best effort)

- App: immersive full screen, `FLAG_SECURE`, `FLAG_KEEP_SCREEN_ON` (enabled only while `LiveQuizPlayerScreen` is displayed), back button intercepted by a `"Leave live quiz?"` dialog that submits `forfeit = true`.
- Focus loss (`ON_PAUSE`, `OnWindowFocusChangeListener` ignoring app dialogs/IME, and multi-window mode) debounces at 2 seconds before calling `log_violation`, displaying `"Warning X of N: stay in the app"` or auto-submitting on limit reached.
- Auth session stability: `AuthSessionViewModel` preserves the active user session if the auth client temporarily emits `Loading` while returning from the background, preventing the nav graph from resetting an active quiz back stack.
- Android cannot truly lock a phone. Detection and flags matter more than
  blocking. Faculty see violation counts in results.

### 7.5 Leaderboard

- Rank by score descending, then `time_taken_sec` ascending.
- Return top 50 plus the caller's own row and true rank (even if outside top 50).
- Include only `counts_for_leaderboard = true`, `is_replay = false`, and
  `status = 'submitted'` (excludes replays, unranked, `forfeited`, and violation
  `auto_submitted` attempts).
- Show full names, initials, or nothing (0 rows when `hidden`), per
  `leaderboard_visibility`.
- During a live quiz and up to 5 minutes after `ends_at`, the app polls `get_leaderboard` every 5 seconds only while the leaderboard screen is visible (`Lifecycle.State.STARTED`) and visibility is not `hidden`. No Realtime subscription in v1 (it avoids
  the 200 connection cap and views cannot be subscribed to).

### 7.6 Result review (unlock rule)

- Open quiz: answers and explanations are available right after each answer
  (`check_answer`) and in the review.
- Live quiz: answers, explanations, and review (`get_attempt_review` and
  `check_answer`) unlock strictly at `ends_at + 30 seconds` (matching the submit
  grace period), never earlier, for all users including faculty test-takers.
- Replay of an ended live quiz: behaves like an open quiz after `ends_at + 30 seconds`.

## 8. Question entry and import

1. **Manual form (v1):** body, 2 to 4 options (v1 target is 4), correct option,
   explanation, unit, optional image on the question and options, optional
   per-question time limit, `lock_option_order`. Goes through `create_question`.
   Questions are live immediately.
2. **Word, PDF, photos, pasted text (week 4, no AI):** on the device only (`ImportSourceReader` -> neutral `ImportBlock`s -> pluggable `QuestionExtractor` / `RuleBasedQuestionExtractor` -> `QuestionImportParser` -> `ImportPreviewScreen` -> batch `create_question` capped at 4 concurrent calls). File contents never leave the phone and are never logged; only confirmed questions are saved.
   - **Limits:** files up to `10 MB`, pasted text up to `200,000` characters, PDF text up to `50` pages, OCR up to `10` pages or `6` photos, and up to `200` questions per import.
   - **`.docx` (`DocxBlockReader`):** unzips `word/document.xml` (no Apache POI), preserves bold/underline/highlight/colored text run flags as correct-answer hints, reconstructs Word auto-numbered lists (`w:numPr` `ilvl 0` = question, `ilvl 1` = option), parses tables with `Question`/`Option A–D`/`Answer`/`Explanation` columns (in any order with synonyms), and skips/counts embedded images.
   - **PDF (`AndroidPdfBlockReader`):** `PdfBox-Android` (initialized once in `SawalApplication`) for text layers; falls back per low-text page to `PdfRenderer` + ML Kit OCR (`10` pages max).
   - **Photos & scans (`AndroidMlKitOcrReader`):** bundled on-device ML Kit text recognition (Latin + Devanagari, no storage permission — system `OpenDocument` and Photo Picker).
   - **Parser & Preview:** recognizes `Q1`/`1.`/`1)`/`(1)`/`Question 1`/Hindi `प्र. 1`/`प्रश्न 1`, `A)`/`a.`/`(A)`/`1)` & single-line inline options, multi-line text, inline `Ans:` / end answer keys / `*` / `✓` / `(correct)` / Word styles, Hindi text, auto-sets `lock_option_order` on `"All of the above"` / `"None of the above"` / `"Both A and B"` (+ Hindi equivalents), detects duplicates in file and subject bank, highlights blocking vs warning issues, persists edits in `SavedStateHandle` + cache snapshot, and handles partial-failure retries without creating duplicates. See [teacher-format-guide.md](teacher-format-guide.md).
3. **AI import (later, optional):** extracted text goes to a free-tier model
   through a Supabase Edge Function, returns structured JSON, and uses the same
   preview screen. Do not build this until asked.

Images are uploaded to a Storage bucket (`question-images`, public read, 300 KB
server limit, JPEG/PNG/WebP), compressed to at most 200 KB (EXIF stripped,
longest edge at most 1280 px) on the device first under object path
`{user_id}/{uuid}.{ext}`. Only active faculty (own `{user_id}/` prefix) and
admins can write to it. The database stores only the relative path in
`image_url`, and the app builds full public URLs from `BuildConfig` at display
time.

## 9. Android structure

```
app/src/main/java/<package>/
  core/        di, network (Supabase client), designsystem, util, error mapping
  data/        remote (supabase-kt data sources), local (Room: cache tables),
               repository implementations
  domain/      models, repository interfaces, small use cases
  feature/
    auth/        sign-in, unified onboarding (student profile + faculty request), pending/rejected screens
    home/        role-specific home tabs (StudentHome, FacultyHome)
    browse/      subjects, units, quiz lists, cross-subject Quizzes tab
    quiz/        open/live players, lobby, results, review, history, share card renderer
    results/     faculty/admin quiz results analytics, score chart, A4 PDF layout & renderer
    leaderboard/ live leaderboard
    faculty/     subjects and units, question form, quiz builder
    importer/    paste, format guide, preview & batch save UI
    profile/     Profile tab (read-only profile, Privacy & data, feedback mailto, version, sign out)
    admin/       faculty approvals, remove content, roles, fix profiles
  navigation/  role-based 4-tab NavigationShell and saved-state NavHost
```

Screens (v1): Sign-in, Student profile onboarding, Faculty verification request,
Faculty pending, Rejected, Student/Faculty/Admin 4-tab shell (`Home`/`Approvals`,
`Browse`/`Subjects`, `History`/`Quizzes`, `Profile`), Open quiz, Live quiz lobby
and player, Result, Review, Leaderboard, Subject and unit editor, Question form,
Quiz builder, Quiz results, Import paste, Format guide, Import preview, Privacy
and data.

## 10. Caching (speed only)

- Room (`SawalDatabase` v5) caches: subjects, units, quiz summaries (including live schedule/visibility metadata and `has_attempts`), question text and options for open quizzes, and attempt history (with rank/visibility share metadata). No live quiz question content, answer keys, or pre-unlock scores are cached.
- Screens read from Room and refresh from the network in the background.
  Use `updated_at` to fetch only changes.
- Never cache answer keys, correct options, or explanations of an unfinished
  live quiz. A live attempt's trusted state lives on the server.
- Images: Coil disk and memory cache. Prefetch the next question's image.
- Weak connection during a live quiz: answers are saved as the student goes; the
  final submit retries for about 30 seconds; a no-internet screen offers Retry.
  Starting a quiz needs internet.

## 11. Results, sharing, export

- Students: a `1080x1350` PNG Share result card generated on-device with Android Canvas (Sawal brand, quiz title, subject, score, percentage, `#rank of total` only when ranked and leaderboard is not `hidden`, optional name via `"Show my name"` toggle, zero questions/answers), shared through the system share sheet using `FileProvider` cache storage. Available immediately for open quizzes and strictly after `ends_at + 30 seconds` unlock for live quizzes.
- Faculty and admins: Results analytics screen (`Results` button on quizzes with attempts) with summary cards, 5-bucket Canvas bar chart, `Live attempts` / `Practice and replays` / `Questions` tabs (`<30%` low-accuracy highlight), search, sort, `Flagged only` filter, and A4 PDF export (pure paginated layout using `PdfDocument`, repeated headers on continuation pages, `Page n of m`, footer `Generated by Sawal on <date>`, saved via `ACTION_CREATE_DOCUMENT` or shared via `FileProvider`).
- Replay attempts are saved and listed separately from ranked live results.

## 12. Auth and onboarding

- **Google sign-in** is the primary route: uses AndroidX Credential Manager (`GetGoogleIdOption`, `GoogleIdTokenCredential`) configured with `BuildConfig.GOOGLE_WEB_CLIENT_ID` (read from Gradle property `GOOGLE_WEB_CLIENT_ID` / `SAWAL_GOOGLE_WEB_CLIENT_ID`, or `local.properties` `GOOGLE_WEB_CLIENT_ID`; when empty, the Google button is hidden). Each sign-in attempt generates a random raw nonce (`GoogleNonceGenerator`), sends its SHA-256 hex digest to Google, and exchanges the returned Google ID token + raw nonce with Supabase Auth via `signInWith(IDToken)` (`Google` provider). Sign-out clears Room/profile caches, Credential Manager state (`clearCredentialState`), and the Supabase session.
- **Email and password** is also supported with email confirmation OFF at first, because Supabase's built-in email sender allows only 2 emails per hour. Add a free custom SMTP later, only for password reset.
- **First login (same server-enforced routing for both Google and email):** Postgres trigger `handle_new_user()` creates `role='student', status='incomplete'`, so new users land directly on the **Student profile** onboarding form (`complete_profile`) with an `"I'm a faculty member"` button at the bottom that opens **Faculty verification** (`request_faculty`). The name field is prefilled from Google display name (`full_name`/`name`) when available and remains editable; `role` and `status` are never taken from the Google account.
- The first admin is set manually in the Supabase dashboard.

## 13. Release readiness, telemetry, and security baseline

- **Build separation & keys:** `debug` reads Supabase and Google Web Client ID from Gradle project properties with `local.properties` fallback. `release` never reads `local.properties` and fails fast during task graph setup unless all 7 release Gradle properties (`SAWAL_PROD_SUPABASE_URL`, `SAWAL_PROD_SUPABASE_ANON_KEY`, `SAWAL_PROD_GOOGLE_WEB_CLIENT_ID`, `SAWAL_KEYSTORE_PATH`, `SAWAL_KEYSTORE_ALIAS`, `SAWAL_KEYSTORE_PASSWORD`, `SAWAL_KEY_PASSWORD`) are supplied. Release enables R8 minification (`isMinifyEnabled = true`) and resource shrinking (`isShrinkResources = true`) using `app/proguard-rules.pro`.
- **Telemetry & logging:** Firebase plugins (`com.google.gms.google-services`, `com.google.firebase.crashlytics`) apply conditionally when `app/google-services.json` exists. Crashlytics collection runs in release builds only (`!BuildConfig.DEBUG`) behind `ErrorReporter` (`NoOpErrorReporter` in debug/tests, `CrashlyticsErrorReporter` in release) and attaches only opaque Supabase `userId`, `role`, and `app_version` — never PII or quiz contents. Expected validation, connectivity, cancellation, and 4xx client errors are filtered out via `ErrorReportingFilter`.
- **Profile & privacy:** `ProfileScreen` (the 4th bottom-nav tab for Student, Faculty, and Admin) shows read-only profile identity fields, app version, `PrivacyDataScreen`, `"Animations and haptics"` toggle (`SharedPreferences("sawal_motion_prefs")`), optional `Send feedback` `mailto:` intent gated on `BuildConfig.SUPPORT_EMAIL` (app and Android versions only), and Sign out.
- **Visual design & code-in-questions:** Uses the neo-brutalist `core/designsystem` (`Space Grotesk` UI typography, `2.5dp` borders, `hardShadow`, lime `#A3E635` / purple `#8A3FFC` accents, `MotionPolicy`-gated springs) and `FormattedQuestionText` (`CodeBlock` for triple-backtick code snippets and inline code spans).
- **Database baseline:** Documented in [SECURITY_REVIEW.md](SECURITY_REVIEW.md); `20261206000016_security_hardening.sql` revokes `EXECUTE` on `public.set_updated_at()` from `public, anon, authenticated` and locks default function grants, verified by `12_security_baseline.test.sql`.

## 14. Out of scope for v1

AI question generation, push notifications, offline mode, same-time
(Kahoot-style) live mode, negative marking, previous-year paper quizzes,
leaderboard Realtime, public share links, Hindi UI.