# GEMINI.md: rules for the AI coding agent

Read this file fully before every task. Then read `docs/SYSTEM_DESIGN.md` and
`docs/BUILD_ORDER_AND_DECISIONS.md`. If anything here conflicts with a chat
prompt, stop and ask the developer.

## What we are building

An Android quiz (MCQ) app for a college. Students take live (timed, ranked)
quizzes and open (untimed, unlimited) quizzes. Faculty create subjects,
questions and quizzes inside the app. Admins approve faculty accounts and manage
content. There is no web admin portal. Everything is free-tier.

## Hard rules (never break, no exceptions)

1. NEVER run `git commit`, `git push`, `git tag`, `git reset`, `git rebase`,
   `git stash`, or any other git command that changes history or the remote.
   Read-only git commands (`status`, `diff`, `log`) are fine.
2. NEVER read, open, print, copy, or search the contents of: `.env*`,
   `local.properties`, `google-services.json`, `*.jks`, `*.keystore`,
   `secrets.*`, service-role keys, or any file that may hold a secret.
3. NEVER run a Supabase CLI command that touches a hosted project
   (`supabase link`, `supabase db push` with `--remote`, `--linked`, or
   `--db-url`, any command with `--remote`, `--linked`, or `--db-url`,
   `supabase migration repair`, `supabase functions deploy`, and so on), and
   never connect to a hosted database. Write migration files and give the
   developer the exact commands; the DEVELOPER runs them. You may run
   local-only commands (`supabase db reset`, `supabase test db`, without
   `--remote`, `--linked`, or `--db-url`) when the developer says the local
   stack is running.
4. NEVER use any ERP data, ERP login, or college ERP website. The app has its
   own backend and its own accounts.
5. NEVER put real keys, URLs, or credentials in code, docs, tests, or logs. Use
   `BuildConfig` fields (for example `BuildConfig.SUPABASE_URL`) that the
   developer fills in locally, and document the field names only.
6. NEVER add paid services, paid SDKs, or anything that needs a billing account.
7. NEVER delete or overwrite files outside this repo.

## Environments

- **local:** Supabase in Docker (`supabase start`). Used for development and SQL
  tests.
- **dev:** the hosted Supabase project for testing the app. Only the developer
  runs `supabase link`, `supabase db push --remote` (after checking
  `supabase db push --remote --dry-run`), and `supabase test db --remote`
  against it.
- **prod:** a separate hosted project created at release time. It gets the same
  migrations and its own keys. Never touch it unless the developer names a
  release step explicitly in chat.
- Never edit a migration that has already been pushed. Add a new migration
  instead.
- Dev and prod keys live only in the developer's `local.properties` (or CI
  secrets), never in the repo. Dev uses fake data only.

## How to work

- Plan first: before writing code, post a short plan (max 10 lines) with the
  files you will create or change and any assumptions.
- Work in small steps from `docs/BUILD_ORDER_AND_DECISIONS.md`. Do only the step
  you were asked to do. Do not start the next step.
- If a requirement is unclear or two docs disagree, ask. Do not guess on
  security, grading, timers, or roles.
- Prefer the simplest design that meets the doc. No extra features, libraries,
  or abstractions that the docs do not ask for.
- End every task with: (1) files created or changed, (2) commands the developer
  should run, (3) what you tested and what you could not test, (4) open
  questions.

## Tech stack (fixed)

- Android: Kotlin, Jetpack Compose (Material 3), Hilt, ViewModel, Coroutines and
  Flow, Navigation Compose, Room (cache only), Coil.
- Backend: Supabase (Postgres, Auth, Storage) through `supabase-kt`. Server
  logic lives in SQL functions (RPC), not in the app.
- Crash reports: Firebase Crashlytics. Nothing else from Firebase except
  optional App Distribution.
- Import helpers: PdfBox-Android (PDF text), Google ML Kit text recognition
  (scans and photos), plain unzip and XML parsing for `.docx`.
- Min SDK 26. Single Gradle module `app` unless the docs say otherwise.

## Architecture rules

- The SERVER is the source of truth for: roles, grading, timers, attempt limits,
  leaderboard eligibility, and when answers may be revealed. The app only
  displays and sends data. The app never computes a score and never decides who
  is ranked.
- Layers: `ui` (Compose screens, ViewModels) -> `domain` (models, small use
  cases) -> `data` (repositories, Supabase and Room data sources). Screens never
  call Supabase directly.
- Screens read lists from Room (cache) and refresh from the network in the
  background (show cached first, then update). Room is a speed cache, not an
  offline mode. Starting any quiz needs internet.
- NEVER cache answer keys, correct options, or explanations of a live quiz that
  has not ended. Never store answers in logs.
- One `UiState` per screen, exposed as `StateFlow`. One-time events through a
  channel or `SharedFlow`. Handle loading, empty, error, and no-internet states
  on every screen.
- Role-based navigation: show admin or faculty screens only for those roles,
  but treat that as convenience. The server enforces everything.

## Security rules

- Every table has RLS enabled. Students cannot read `quiz_answer_keys`, removed
  questions, or other students' attempts.
- Every new table needs RLS and explicit least-privilege GRANTs in the same
  migration, because Supabase no longer auto-grants to API roles. Never GRANT
  ALL. `anon` gets nothing unless the data is public.
- Students never write attempts directly. Only the SQL functions listed in
  `docs/SYSTEM_DESIGN.md` can.
- All SQL functions that change data are `security definer`, set a safe
  `search_path`, check the caller's role and status inside the function, and are
  revoked from `public` and `anon`.
- Never trust a client value for `role`, `status`, `user_id`, `score`,
  `counts_for_leaderboard`, or `is_replay`.
- Validate and trim all text input in the app AND in SQL (length limits,
  non-empty, option counts, one correct option for single-answer questions).
- Images: faculty-only upload to Storage, compressed to about 200 KB on the
  device before upload.

## Code conventions

- Kotlin official style. Meaningful names. No wildcard imports. No dead code or
  commented-out code.
- Compose: stateless composables with state hoisting, previews for key screens,
  no business logic in composables.
- Strings in `strings.xml`. No hard-coded user-facing text. Keep Hindi support
  possible but do not build it now.
- Coroutines: no `GlobalScope`; inject dispatchers; never block the main thread.
- SQL: migrations in `supabase/migrations/` with timestamped names, one concern
  per file, idempotent where practical, with comments on every policy and
  function saying who may call it and why.
- Errors: map server errors to clear user messages. Never show raw exceptions.
- Dates and times: store UTC (`timestamptz`), compare using the server clock.

## Testing

- SQL: tests in `supabase/tests/` that prove the security rules (students cannot
  read keys, cannot write attempts, cannot submit late, and so on).
- Android: unit tests for ViewModels and repositories (fakes, no network);
  parser tests for the Word, PDF, and pasted-text question importer using sample
  files in `app/src/test/resources/`.
- Do not claim something works unless you ran it. Say clearly what you could not
  run.

## Emulator testing (allowed)
- You may start an Android emulator, install the debug build, and drive the UI to test features yourself. After each step's code is done, run the new feature on the emulator as student, faculty and admin as relevant, and put in your report what you saw: screens reached, errors, anything broken, and what you could not verify. Fix bugs you find inside the current step's scope.
- Emulator tests run ONLY against the LOCAL Supabase stack. Never point a build at a hosted project. Build for the emulator with Gradle project properties, never by editing local.properties: `.\gradlew.bat installDebug -PSAWAL_SUPABASE_URL=http://10.0.2.2:54321 -PSAWAL_SUPABASE_ANON_KEY=<anon key printed by npx supabase status>`. Never write that key into any file or report.
- Create test accounts by signing up in the app (email confirmation is off) on the local stack only, using emails like student1.test@sawal.local, faculty1.test@sawal.local, admin1.test@sawal.local and a throwaway password. Promote faculty and admin roles with local SQL on the local database container. Never create test accounts on a hosted project.
- Never put passwords, keys or tokens in reports or screenshots.

## Definition of done for any step

1. Builds without errors or new warnings.
2. Matches `docs/SYSTEM_DESIGN.md`. If you had to deviate, say why.
3. Security rules above still hold.
4. Tests for the step exist and pass, or you explain why they could not run.
5. The final report is posted in the format under "How to work".

## Where things are

- `docs/SYSTEM_DESIGN.md`: architecture, data model, server functions, flows.
- `docs/BUILD_ORDER_AND_DECISIONS.md`: decisions with reasons, and the build
  order with "done when" checks.
- `supabase/migrations/`: database changes. `supabase/tests/`: SQL tests.
- `app/`: the Android app.