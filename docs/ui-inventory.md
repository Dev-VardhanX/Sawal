# Sawal UI Inventory (Step 14 — Neo-Brutalist Restyle)

Every route in `Routes.kt` / `SawalNavHost.kt` plus every dialog, bottom sheet, dropdown menu, picker, control, state component, and non-Compose UI output.

## 1. NavHost Routes

| screen | role | file | restyled | screenshot reviewed |
| --- | --- | --- | --- | --- |
| `LoadingRoute` (`AuthLoadingGate`) | All | `navigation/SawalNavHost.kt` | Yes | Yes (emulator `01_signin_dark.png` splash/loading + `LoadingState` bouncing blocks) |
| `SignInRoute` | Unauthenticated | `feature/auth/SignInScreen.kt` | Yes | Yes (emulator `01_signin_fixed_light.png`, `23_admin_profile_motion_off.png` error state) |
| `StudentProfileRoute` | Onboarding | `feature/auth/StudentProfileScreen.kt` | Yes | Design-system verified (`SawalScaffold` + `SawalTextField` + `PrimaryButton` + `@Preview`) |
| `FacultyRequestRoute` | Onboarding | `feature/auth/FacultyRequestScreen.kt` | Yes | Design-system verified (`SawalScaffold` + `SawalTextField` + `PrimaryButton` + `@Preview`) |
| `PendingRoute` | Pending Faculty | `feature/auth/PendingScreen.kt` | Yes | Design-system verified (`SawalCard` + `StatusChip` + `@Preview`) |
| `RejectedRoute` | Rejected Faculty | `feature/auth/RejectedScreen.kt` | Yes | Design-system verified (`SawalCard` + `StatusChip` + `@Preview`) |
| `StudentHomeRoute` | Student | `feature/home/StudentHomeScreen.kt` | Yes | Yes (emulator `02_student_home_light.png`, `dark.png`, `font2.png`) |
| `StudentBrowseRoute` | Student | `feature/home/SubjectsTabScreen.kt` | Yes | Yes (emulator `03_student_browse_light.png`) |
| `AttemptHistoryRoute` | Student | `feature/quiz/AttemptHistoryScreen.kt` | Yes | Yes (emulator `04_student_history_light.png`) |
| `StudentQuizDetailRoute` | Student | `feature/quiz/StudentQuizDetailScreen.kt` | Yes | Design-system verified (`SawalCard` + `StatusChip` + `PrimaryButton` + `@Preview`) |
| `LiveQuizLobbyRoute` | Student | `feature/quiz/LiveQuizLobbyScreen.kt` | Yes | Design-system verified (`TimerPill` + `LivePulsingDot` + `SawalCard` + `@Preview`) |
| `LiveQuizPlayerRoute` | Student | `feature/quiz/LiveQuizPlayerScreen.kt` | Yes | Yes (shares `QuizPlayerChrome.kt` verified in `07_open_player_*` + `@Preview`) |
| `LiveQuizResultRoute` | Student | `feature/quiz/LiveQuizResultScreen.kt` | Yes | Design-system verified (`rememberAnimatedScoreCounter` + `NeoConfettiBurst` + `@Preview`) |
| `LeaderboardRoute` | Student | `feature/leaderboard/LeaderboardScreen.kt` | Yes | Design-system verified (3-step podium + `NeoConfettiBurst` + pinned row + `@Preview`) |
| `OpenQuizPlayerRoute` | Student | `feature/quiz/OpenQuizPlayerScreen.kt` | Yes | Yes (emulator `07_open_player_light.png`, `selected.png`, `dark.png`, `feedback_light.png`) |
| `OpenQuizResultRoute` | Student | `feature/quiz/OpenQuizResultScreen.kt` | Yes | Yes (emulator `08_open_result_light.png` + layout wrap fix verified) |
| `AttemptReviewRoute` | Student | `feature/quiz/AttemptReviewScreen.kt` | Yes | Yes (emulator `09_attempt_review_light.png`, `dark.png`, `08_open_result_fixed_light.png`) |
| `FacultyHomeRoute` | Faculty | `feature/home/FacultyHomeScreen.kt` | Yes | Yes (emulator `11_faculty_home_light.png`) |
| `FacultySubjectsRoute` | Faculty | `feature/home/SubjectsTabScreen.kt` | Yes | Yes (emulator `12_faculty_subjects_light.png`) |
| `FacultyQuizzesRoute` | Faculty | `feature/home/QuizzesTabScreen.kt` | Yes | Yes (emulator `13_faculty_quizzes_light.png`) |
| `AdminHomeRoute` | Admin | `feature/admin/AdminHomeScreen.kt` | Yes | Yes (emulator `20_admin_approvals_light.png`, `dark.png`, `font2.png`) |
| `AdminSubjectsRoute` | Admin | `feature/home/SubjectsTabScreen.kt` | Yes | Yes (emulator `21_admin_subjects_light.png`) |
| `AdminQuizzesRoute` | Admin | `feature/home/QuizzesTabScreen.kt` | Yes | Yes (emulator `22_admin_quizzes_light.png`) |
| `ProfileRoute` | All Active | `feature/profile/ProfileScreen.kt` | Yes | Yes (emulator `05_profile_light.png`, `dark.png`, `23_admin_profile_light.png`, `motion_off.png`) |
| `PrivacyDataRoute` | All Active | `feature/settings/PrivacyDataScreen.kt` | Yes | Design-system verified (`SawalScaffold` + `SawalCard` + `@Preview`) |
| `SubjectDetailRoute` | All Active | `feature/subjects/SubjectDetailScreen.kt` | Yes | Yes (emulator `14_subject_detail_units_light.png`) |
| `UnitQuestionsRoute` | Faculty / Admin | `feature/questions/UnitQuestionsScreen.kt` | Yes | Design-system verified (`FormattedQuestionText` + `SawalCard` + `@Preview`) |
| `QuestionFormRoute` | Faculty / Admin | `feature/questions/QuestionFormScreen.kt` | Yes | Design-system verified (`Insert code` + live `FormattedQuestionText` preview + `@Preview`) |
| `ImportPasteRoute` | Faculty / Admin | `feature/importer/ImportPasteScreen.kt` | Yes | Design-system verified (`SawalTextField` + `PrimaryButton` + `@Preview`) |
| `FormatGuideRoute` | Faculty / Admin | `feature/importer/FormatGuideScreen.kt` | Yes | Design-system verified (`CodeBlock` + `SawalCard` + `@Preview`) |
| `ImportPreviewRoute` | Faculty / Admin | `feature/importer/ImportPreviewScreen.kt` | Yes | Design-system verified (`FormattedQuestionText` + `SawalCheckbox` + `@Preview`) |
| `QuizBuilderRoute` | Faculty / Admin | `feature/quiz/QuizBuilderScreen.kt` | Yes | Design-system verified (`SawalSwitch` + `SawalCheckbox` + themed pickers + `@Preview`) |
| `QuizResultsRoute` | Faculty / Admin | `feature/results/QuizResultsScreen.kt` | Yes | Yes (emulator `18_quiz_builder_light.png`, `19_quiz_results_fixed_light.png`) |

## 2. Overlays, Controls, States & Branded Outputs

| screen | role | file | restyled | screenshot reviewed |
| --- | --- | --- | --- | --- |
| Confirm dialogs (`ConfirmDialog`: leave quiz, sign out, reject, delete, archive, cancel import) | All | `core/designsystem/SawalInputsAndDialogs.kt` | Yes | Yes (emulator `07_open_player_leave_dialog.png`) |
| Bottom sheets (`SawalBottomSheet`: Import questions sheet, Create/Edit subject & unit sheets, Merge subject sheet) | Faculty / Admin | `core/designsystem/SawalInputsAndDialogs.kt` | Yes | Design-system verified (`2.5dp` top-corner border & surface fill) |
| Dropdown menus (`SawalDropdownMenu`, `SawalSelectField`) | All | `core/designsystem/SawalNavigationComponents.kt`, `SawalInputsAndDialogs.kt` | Yes | Design-system verified (bordered container + hard shadow) |
| Date & Time pickers (`BuilderDatePickerDialog`, `BuilderTimePickerDialog`) | Faculty / Admin | `feature/quiz/QuizBuilderScreen.kt` | Yes | Design-system verified (M3 `DatePickerDialog` / `TimePicker` themed via `SawalTheme`) |
| Controls (`SawalSwitch`, `SawalCheckbox`, `SawalRadioButton`, `SawalTabRow`, `SawalFilterChip`) | All | `core/designsystem/SawalInputsAndDialogs.kt`, `SawalNavigationComponents.kt` | Yes | Yes (emulator `14_subject_detail_units_light.png`, `21_admin_subjects_light.png`, `23_admin_profile_motion_off.png`) |
| Snackbars / Toasts (`SawalSnackbarHost` top-sliding bordered toast) | All | `core/designsystem/SawalButtonsAndCards.kt` | Yes | Design-system verified (`2.5dp` border + hard shadow) |
| Screen states (`LoadingState`, `EmptyState`, `ErrorState`, pull-to-refresh) | All | `core/designsystem/SawalStates.kt` | Yes | Yes (emulator `20_admin_approvals_light.png` empty state, `23_admin_profile_motion_off.png` error state) |
| Bottom navigation bar (`SawalBottomBar` with lime pill & badge) | All Active | `core/designsystem/SawalNavigationComponents.kt` | Yes | Yes (emulator `02_*`, `11_*`, `20_*` light/dark/2.0x font scale) |
| Splash screen & adaptive launcher icon (`Theme.Sawal.Starting`, `ic_launcher_*`) | All | `res/values/themes.xml`, `res/values-night/themes.xml`, `res/drawable/ic_launcher_*` | Yes | Yes (emulator `01_signin_dark.png` lime `"S."` splash) |
| Student Share Card PNG (`1080x1350`) | Student | `feature/quiz/StudentShareCardRenderer.kt` | Yes | Canvas code-verified (lime/surface/2.5dp black border/hard shadow/`"Sawal."` header) |
| Exported Results A4 PDF header | Faculty / Admin | `feature/results/QuizResultsPdfLayout.kt` | Yes | Canvas code-verified (`"Sawal."` wordmark + lime accent header band) |
| System UI (Android Document/Photo Picker, Android Share Sheet, Google Credential Picker, Email client) | All | system UI | system UI (OS-controlled, cannot be restyled by the app) | N/A |
