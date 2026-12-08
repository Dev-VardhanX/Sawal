# Build order and decisions

Version 2, 5 December 2026. Do one step at a time, in order. Do not start a step
until the developer says so. Each step ends with its "done when" checks.

## Part A: decisions (with reasons)

| # | Decision | Reason |
|---|---|---|
| D1 | Separate app with its own Supabase project | Keeps data, keys, and risk separate from any other app |
| D2 | No web admin portal; admin and faculty tools live in the app | One codebase, less work; server rules keep it safe |
| D3 | No offline mode; Room is only a speed cache | Quizzes need the server clock and hidden answers |
| D4 | Two quiz kinds: live and open; a live quiz becomes open after `ends_at` | Matches the HOD's wish: timed live quizzes, untimed practice later |
| D5 | Same question set for everyone; optional shuffle of question and option order per student | Fair ranking and less copying; order saved per attempt |
| D6 | Own-pace live quizzes first | Per-student shuffle makes a same-time (Kahoot-style) mode impossible; it is later and optional |
| D7 | Timers: total time and per-question time, creator sets a default with overrides | Flexible for different quiz styles |
| D8 | Server is the source of truth for grading, timers, eligibility, and reveal rules | Students cannot cheat by editing the app or the phone clock |
| D9 | Answer keys live in a table students can never read | Row-level security guarantees it even if the app is modified |
| D10 | Live-quiz answers are released only after `ends_at + 30 seconds` | Early finishers and submit-grace traffic cannot pass answers to active takers |
| D11 | Leaderboard: score desc, then time asc; ranked only if joined within the grace period (default 5 minutes) | Fair to those who start on time; late joiners can still take part |
| D12 | Leaderboard is polled every 5 seconds, not Realtime | Views cannot be subscribed to; avoids the free-tier 200 connection cap |
| D13 | Anti-cheat is best effort: full screen, `FLAG_SECURE`, no back button, focus-loss logging, auto-submit after a limit | Android cannot fully lock a phone; detection plus flags is realistic |
| D14 | Photo questions and photo options; images compressed to about 200 KB | Free storage is 1 GB; faster loading |
| D15 | Sign-in: Google (main) and email with password; email confirmation OFF at first | Built-in email sending allows 2 emails per hour; free custom SMTP later for resets |
| D16 | Students enter name, branch, year, section, college roll at first login; roll is unique; students cannot edit later | Reliable identification without college emails |
| D17 | Faculty need admin approval before getting faculty powers | Anyone with a Google account can install the app |
| D18 | Faculty questions go live immediately; admins can remove any | Faculty are trusted and approved; avoids an approval bottleneck |
| D19 | Faculty create subjects and units; one shared question bank per subject | The app ships empty; faculty own the content |
| D20 | Admins: the developer and the HOD | Setup and oversight |
| D21 | CSV import dropped. Manual form first; Word, PDF, pasted-text import later; AI import later and optional | Teachers are not technical; CSV is too hard for them |
| D22 | Word, PDF, and pasted-text import runs on the device with a parser and a preview screen | Free, private, and no AI cost |
| D23 | Results: students get a share card (image); faculty get a PDF download; Excel-ready file later | No hosting needed; faculty need a file for records |
| D24 | Everything free: Supabase free plan, Firebase Crashlytics, Android Studio, GitHub | The developer wants zero cost |
| D25 | No deadline: about 4 weeks plus a pilot, quality first | The HOD wants the best result, not the fastest |

## Part B: build order

Order inside every step: database first, then data layer, then UI, then tests.

### Week 1: foundation

**S1. Database and security (SQL only, no Android code)**
- Create: migrations for all tables in `docs/SYSTEM_DESIGN.md`, RLS policies, and
  the functions `complete_profile`, `request_faculty`, `review_faculty`,
  `set_role`, `create_question`, `update_question`, `start_attempt` (with
  resume), `save_answer`, `log_violation`, `submit_attempt`, `check_answer`,
  `get_leaderboard`, `get_quiz_results`.
- Tests in `supabase/tests/`.
- Done when: all SQL tests pass on a LOCAL Supabase, and tests prove that a
  student cannot read `quiz_answer_keys`, removed questions, or other students'
  attempts; cannot write attempts directly; cannot submit after the time limit;
  cannot call `check_answer` on a live quiz before `ends_at`; cannot approve
  themselves as faculty; cannot reuse a `college_roll`; and a pending faculty
  member cannot create questions.

**S2. Android project skeleton**
- Create: Gradle setup, Hilt, theme, Navigation, Supabase client wiring through
  `BuildConfig` fields, Crashlytics hook, base error and loading components.
- Done when: the app builds, launches to a placeholder sign-in screen, and no
  secret appears in the repo.

**S3. Auth, profile, faculty approval**
- Create: Google and email sign-in, role choice, student profile screen, faculty
  pending screen, admin approval screen, role-based navigation.
- Done when: a new student completes the profile and reaches Home; a new faculty
  account sees the pending screen; an admin can approve it; a student cannot
  reach faculty or admin screens even by calling the functions directly.

**S4. Subjects and units**
- Create: faculty create, edit subjects and units; admin rename, merge, archive;
  students browse; Room cache with refresh.
- Done when: an empty app shows a clear "create your first subject" state for
  faculty and "nothing here yet" for students, and lists open instantly from cache.

### Week 2: questions and open quizzes

**S5. Question form**
- Create: manual question form (body, options, correct option, explanation,
  unit, optional image, optional time limit, lock option order), image
  compression and upload, edit and remove own questions.
- Done when: a faculty member adds a question with an image option and it
  appears in the subject bank; a student cannot see it removed; invalid input is
  rejected in the app and in SQL.

**S6. Quiz builder (open quizzes first)**
- Create: pick questions from the subject bank, set shuffle toggles, publish an
  open quiz; the student quiz list.
- Done when: a published open quiz shows up for students.

**S7. Open quiz player**
- Create: untimed player, instant `check_answer` feedback, result screen, mistake
  review, attempt history storage.
- Done when: a student completes an open quiz, sees score and review, and
  retakes it; answers never appear in Room or logs for unfinished live quizzes.

### Week 3: live quizzes

**S8a. Live quiz server (SQL only, no Android UI changes)**
- Implemented in `supabase/migrations/20261206000014_live_quizzes.sql`: extended `create_quiz`/`update_quiz` for live schedule/timing/violation/grace/visibility with pre-start & zero-attempt locks, added `get_server_time()` and forward-only `show_question(attempt_id, position)`, audited `start_attempt` (`least(started_at + total_time_sec, ends_at)` hard-stop deadline, `server_now`, `current_position`), `save_answer` (current question + 2s question tolerance), idempotent `log_violation` with `last_violation_at`, `submit_attempt` (`deadline + 30s`), `ends_at + 30s` answer unlock for all roles, and top-50 + caller row/rank `get_leaderboard`.
- Verified by `supabase/tests/database/10_live_quizzes.test.sql` + updated `05_api_grants.test.sql`.

**S8b. Live quiz player & builder UI (Android)**
- Implemented: Open/Live builder selector, schedule date/time pickers and live validation rules (`QuizRules`), live status badges (`Draft`/`Upcoming`/`Live now`/`Ended`/`Archived`), `TimeSource` + `ServerClock` offset, Student Home & Subject/Quiz Detail live sections + grace/unlock countdowns, Room v4 live metadata cache, `LiveQuizLobbyScreen`, `LiveQuizPlayerScreen`/`ViewModel` (immersive fullscreen, `FLAG_SECURE` + `FLAG_KEEP_SCREEN_ON`, Leave/forfeit Back dialog, 2s debounced focus-loss `log_violation`, `show_question` forward-only flow, immediate `save_answer` with backoff retry, 30s submit retry window, resume at `current_position` / auto-submit if deadline passed), `LiveQuizResultScreen` (withholding scores until `ends_at + 30s`), `LeaderboardScreen` (5s `STARTED`-lifecycle polling), and Open Quiz Player `Check` vs `Skip` fix + foreground `AuthSession.Loading` preservation fix.
- Verified via unit tests (`FakeTimeSource`, `ServerClockTest`, `QuizRulesLiveTest`, `OpenQuizPlayerViewModelTest`, `LiveQuizPlayerViewModelTest`, `LeaderboardViewModelTest`, `AuthSessionViewModelTest`) and local-stack Android emulator smoke tests.

**S9. Faculty results, PDF download, and student share card**
- Implemented in `supabase/migrations/20261206000015_quiz_results.sql` and Android UI/export layers: extended `get_quiz_results(quiz_id)` (ranks aligned with `get_leaderboard`, `in_progress` scores masked as NULL, no selected options/keys), added `get_quiz_summary(quiz_id)` (status/flag counts, ranked summary metrics, 5 score buckets) and `get_question_stats(quiz_id)` (submitted-only answer/correct/skip/option pick counts), extended `list_my_attempts` with rank/visibility metadata, wired `Results` button on quizzes with attempts (`SubjectDetail`), built `QuizResultsScreen` (summary cards, Compose Canvas bar chart, Live vs Practice/Replays vs Questions `<30%` tabs, search, sort, Flagged filter), pure A4 `QuizResultsPdfLayout` + `PdfDocument` exporter (`ACTION_CREATE_DOCUMENT` & `FileProvider` share), and `1080x1350` Canvas `StudentShareCardRenderer` (`"Show my name"` toggle, unlock & visibility gating on `OpenQuizResult`, `LiveQuizResult`, and `AttemptHistory`).
- Verified by `supabase/tests/database/11_quiz_results.test.sql`, unit tests (`QuizResultsViewModelTest`, `QuizResultsPdfLayoutTest`, `ShareCardRulesTest`, `SubjectDetailViewModelTest`, `OpenQuizResultViewModelTest`, `LeaderboardViewModelTest`), and local-stack emulator smoke tests (including pulled 2-page PDF and `1080x1350` PNG checks).

**S10. Google sign-in**
- Implemented in Gradle catalog + `BuildConfig.GOOGLE_WEB_CLIENT_ID` (`BackendConfig.isGoogleSignInEnabled`), `GoogleNonceGenerator` (random raw nonce + SHA-256 hex digest for Google -> raw nonce for Supabase `signInWith(IDToken)`), `AndroidGoogleCredentialClient` (`GetGoogleIdOption` / `GoogleIdTokenCredential` + `clearCredentialState()` on sign-out), `SignInScreen`/`ViewModel` (`"Continue with Google"` hidden when client ID empty; silent cancel; mapped no-account/network/invalid-token errors), editable Google display-name prefill in `StudentProfileViewModel` & `FacultyRequestViewModel`, and `PercentageRounding` fix across `QuizResultsScreen` / `LiveQuizResultScreen` (rounds `63.5%` to `64%`).
- Verified via JVM unit tests (`GoogleNonceGeneratorTest`, `SignInViewModelTest`, `StudentProfileViewModelTest`, `FacultyRequestViewModelTest`, `AuthSessionViewModelTest`, `SupabaseAuthRepositoryTest`, `ErrorMapperTest`, `PercentageRoundingTest`) and local-stack emulator checks (email sign-in end-to-end, hidden vs visible Google button toggle, and graceful error on device without Google account). Real Google account picker sign-in against Google Cloud OAuth + hosted Supabase still requires running on a dev build with Play Store Google account + `GOOGLE_WEB_CLIENT_ID`.

### Week 4: import, polish, pilot

**S11. Word, PDF, pasted-text import**
- Implemented behind `QuestionExtractor` + `RuleBasedQuestionExtractor` with neutral `ImportBlock` readers (`TextBlockReader`, pure-Kotlin `DocxBlockReader` with `w:numPr`, run styling, tables & skipped-image count, `AndroidPdfBlockReader` with `PdfBox-Android` + `PdfRenderer` fallback, and bundled ML Kit Latin + Devanagari `AndroidMlKitOcrReader`), pure-Kotlin `QuestionImportParser` (numbered/Q/Hindi headers, inline & multi-line options, inline/end/marker/style answers, `lock_option_order` auto-detection, file/bank duplicates, issue flags, 10 MB / 200k chars / 50 PDF pages / 10 OCR pages / 6 photos / 200 questions limits), `UnitQuestionsScreen` Import sheet (`OpenDocument` + Photo Picker, zero storage permission), `FormatGuideScreen` + `docs/teacher-format-guide.md`, `ImportPasteScreen`, and `ImportPreviewScreen`/`ViewModel` (inline editing, `"Needs attention only"`, `SavedStateHandle` + draft cache persistence, max-4 parallel `create_question` saves with partial-failure retry & zero duplicate guarantee).
- Verified by `QuestionImportFixturesTest` (12 fixtures under `app/src/test/resources/import/`) and `ImportPreviewViewModelTest` (`.\gradlew.bat assembleDebug` + `.\gradlew.bat testDebugUnitTest`); emulator end-to-end check pending sufficient free disk space on `C:` to boot an AVD.

**S12a. Release readiness (complete)**
- Implemented:
  - **Settings & Privacy:** `SettingsScreen`, `PrivacyDataScreen`, `SettingsViewModel`, and `FeedbackIntentBuilder` reachable from Student, Faculty, and Admin Home screens (`SettingsRoute`, `PrivacyDataRoute`), displaying read-only profile identity fields, `Sign out`, app version, privacy disclosures, and `SUPPORT_EMAIL`-gated `mailto:` feedback (app & Android version only).
  - **Build types, R8 & branding:** Separate debug vs release Gradle configuration (`app/build.gradle.kts` — release never reads `local.properties` and fails fast naming missing `SAWAL_PROD_*` / `SAWAL_KEYSTORE_*` properties), `SAWAL_VERSION_CODE` / `SAWAL_VERSION_NAME`, R8 minification & resource shrinking (`app/proguard-rules.pro`), original Sawal vector adaptive launcher icon (`ic_launcher_background.xml` / `ic_launcher_foreground.xml`), `core-splashscreen` `Theme.Sawal.Starting` light/night themes + `installSplashScreen()`.
  - **Crashlytics & quality:** Conditional Google Services & Crashlytics plugins (`google-services.json` presence check), release-only collection (`!BuildConfig.DEBUG`) behind `ErrorReporter` (`NoOpErrorReporter` in debug/tests, `CrashlyticsErrorReporter` in release) wired across all 7 repository boundaries via `reportedCall` + `ErrorReportingFilter`, opaque `userId`/`role`/`app_version` context in `AuthSessionViewModel`, 0 lint errors, `.imePadding()` on forms, removed template `ExampleUnitTest` and `TODO`, and added `ErrorReporterTest` & `SettingsAndFeedbackTest`.
  - **Security review & regression checklist:** [SECURITY_REVIEW.md](SECURITY_REVIEW.md), `20261206000016_security_hardening.sql`, `supabase/tests/database/12_security_baseline.test.sql` (289/289 pgTAP assertions pass), and [regression-checklist.md](regression-checklist.md) executed on `perf_avd` against local Docker Supabase across Admin, Faculty, and Student flows (including Dark Mode + 200% font scale).

**S13. UX & UI overhaul (complete)**
- Implemented `core/designsystem` (academic indigo `#3949AB` primary, warm amber `#F9A825` Live-only accent, true-dark theme, `SawalShapes`, `SawalSpacing`, `SawalTypography`, `SawalScaffold`, `SawalTopBar`, `SawalBottomBar`, `SawalButtonsAndCards`, `SawalInputsAndDialogs`, `SawalStates`, documented in [design-system.md](design-system.md)).
- Replaced separate Home/Settings flows with a role-adaptive 4-tab `NavigationShell` (`Student`: Home / Browse / History / Profile; `Faculty`: Home / Subjects / Quizzes / Profile; `Admin`: Approvals [with pending badge] / Subjects / Quizzes / Profile), consolidated `SettingsScreen` into `ProfileScreen`, and replaced `RoleChoiceScreen` with direct student onboarding + `"I'm a faculty member"` link.
- Migrated all screens to `core/designsystem` with recreation-safe navigation (`AuthRouter` idempotence, portrait lock, saved nav state), added `DesignSystemUsageTest`, and verified on `perf_avd` against local Docker Supabase in light, dark, and `2.0x` font scale.

**S14. Neo-brutalist restyle, motion layer & code-in-questions (complete)**
- Restyled the entire app (`core/designsystem`, all 33 NavHost routes in [ui-inventory.md](ui-inventory.md), dialogs, bottom sheets, dropdowns, switches/checkboxes/radios, snackbars, launcher icon, splash screen, `1080x1350` student share card PNG, and A4 exported PDF header) in the neo-brutalist visual language sampled from [quiz-style.png](design-reference/quiz-style.png) (`#F9FBFC` / `#0E1015` backgrounds, `#A3E635` lime, `#8A3FFC` purple, `2.5dp` borders, `4dp` unblurred `hardShadow`, tactile press translation, and bundled Space Grotesk typography with SIL OFL notice in [third-party-notices.md](third-party-notices.md)).
- Added `core/designsystem/motion` (`MotionTokens`, `MotionPolicy` synced with `Settings.Global.ANIMATOR_DURATION_SCALE` and Profile `"Animations and haptics"` toggle, `staggeredFadeUp`, `rememberAnimatedScoreCounter`, `NeoConfettiBurst`, `LivePulsingDot`).
- Added `CodeMarkdownParser` + `FormattedQuestionText` (`CodeBlock` for triple-backtick fences and inline code spans), fence-aware `QuestionImportParser`, `"Insert code"` + live preview in `QuestionFormScreen`, and updated [teacher-format-guide.md](teacher-format-guide.md) (`.docx` monospace-run auto-fencing skipped — authors use triple backticks).
- Added `ContrastTest`, `ColorUsageTest`, `UiInventoryTest`, `CodeMarkdownParserTest`, and expanded `DesignSystemUsageTest`; visually reviewed emulator captures in `docs/ui-review/step14/` and logged `gfxinfo` metrics in [regression-checklist.md](regression-checklist.md).

**S12b. Production project, final QA & pilot (next)**
- Create hosted prod Supabase & Firebase projects, configure Google Cloud OAuth prod SHA-1 & Web Client ID, run hosted migration dry-run/push & `supabase test db --remote`, assemble signed prod release APK/AAB with `SAWAL_PROD_*` + `SAWAL_KEYSTORE_*` properties, execute full live/open pilot with faculty + ~10 students, and collect pilot fix list.

## Part C: after v1 (do not build unless asked)

Bookmarks, search, multi-correct and true/false questions, Excel-ready export,
AI question import, push notifications, same-time live mode, previous-year paper
quizzes, negative marking, Hindi and English toggle.

## Part D: open items for the developer (not for the agent)

- App name and package id (needed for the Supabase and Firebase projects).
- Google sign-in setup checklist (for each environment: dev and prod):
  1. **Google Cloud OAuth consent screen:** Configure External (or Internal Workspace) consent screen with app name, support email, and scopes (`openid`, `email`, `profile`). Add test users if publishing status is Testing.
  2. **OAuth Web client ID:** Create a *Web application* OAuth 2.0 Client ID in Google Cloud Console (no redirect URI needed for native ID-token exchange, or add Supabase callback if also used on web).
  3. **OAuth Android client IDs:** Create an *Android* OAuth 2.0 Client ID for `com.devvardhan.sawal` using each signing key's **SHA-1** fingerprint (one for debug keystore, one for Play App Signing / release keystore).
  4. **Supabase Auth Google provider:** Enable Google in Supabase Dashboard -> Authentication -> Providers -> Google, paste the *Web* client ID (+ client secret if required by the dashboard form; under Authorized Client IDs include the Web client ID, and keep "Skip Nonce Checks" OFF because the app sends raw nonce + SHA-256 hash).
  5. **Local build config:** Set `GOOGLE_WEB_CLIENT_ID=<web-client-id>` in `local.properties` (never commit secrets), or pass `-PGOOGLE_WEB_CLIENT_ID=...` / `-PSAWAL_GOOGLE_WEB_CLIENT_ID=...` on Gradle builds.
- Free custom SMTP later for password reset (Gmail app password or Brevo).
- Three sample question documents from teachers, for S11 (place real teacher files in git-ignored `local-samples/`).
- Check Supabase and Gemini free-tier limits before the pilot.

## Known gaps

- **(b) Removed questions in historical result reviews:** When a question is
  removed (`removed = true`), a student's old result review must still show it.
  Handled for `get_attempt_review` in S7; keep the same rule when adding live
  quiz reviews in S8.