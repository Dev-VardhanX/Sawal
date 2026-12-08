# Manual Regression Checklist — Sawal (S1–S12a)

Run all role checks on an Android emulator or device pointed **only** at the local Supabase stack (`SAWAL_SUPABASE_URL=http://10.0.2.2:54321`). Mark each check `PASS`, `FAIL`, or `NOT TESTED` with notes.

---

## Pre-flight Setup

1. Start local Supabase (`npx supabase start`) and reset fixtures cleanly (`npx supabase db reset`).
2. Run SQL baseline & security tests (`npx supabase test db`).
3. Install debug APK against the local stack:
   ```powershell
   .\gradlew.bat installDebug -PSAWAL_SUPABASE_URL=http://10.0.2.2:54321 -PSAWAL_SUPABASE_ANON_KEY=<local-anon-key>
   ```
4. Prepare local test accounts (email confirmation off) and promote roles via local SQL (`faculty1.test@sawal.local` approved faculty, `admin1.test@sawal.local` admin, `student1.test@sawal.local` student).

---

## 1. Auth, Onboarding & Settings (All Roles)

- [ ] App launches with Sawal vector adaptive icon and branded Splash Screen.
- [ ] Sign-in screen renders in light mode and dark mode; form inputs stay above keyboard (`imePadding`).
- [ ] Email Sign Up works and routes new account to Role Choice screen.
- [ ] Email Sign In rejects wrong password cleanly and signs in valid accounts.
- [ ] Google Sign-In button hides when `GOOGLE_WEB_CLIENT_ID` is empty, and shows a clear user message on emulators without a Google account when configured.
- [ ] Student onboarding: Name, Branch, Year (1–4), Section, Roll Number -> saves and navigates to Student Home; duplicate roll number shows clear error.
- [ ] Faculty onboarding: Name + optional Department -> navigates to Pending screen; tapping **Refresh status** updates to Faculty Home once approved by Admin.
- [ ] Settings reachable from Student Home, Faculty Home, and Admin Home:
  - [ ] Displays read-only Name, Role, Email, and role-specific identity fields (Branch/Year/Section/Roll for Student; Department for Faculty).
  - [ ] Shows **App version** (`versionName (versionCode)`).
  - [ ] Opens **Privacy and data** screen (what is stored, who sees it, deletion request steps).
  - [ ] **Send feedback** row is hidden when `SUPPORT_EMAIL` is empty and opens `mailto:` containing only app version and Android version when configured.
  - [ ] **Sign out** clears cached Room state and returns cleanly to Sign-in screen.

---

## 2. Admin Workflows

- [ ] Pending Faculty Queue loads pending requests and displays department/email.
- [ ] **Approve** moves faculty account to active status (verified via faculty sign-in).
- [ ] **Reject** rejects pending request cleanly (verified via rejected screen on that account).
- [ ] Subjects & Units tab:
  - [ ] Create subject, Rename subject, Archive & Unarchive subject, toggle **Show archived**.
  - [ ] Merge one subject into another (`merge_subjects`), verifying units/questions/quizzes move and source subject is removed.
  - [ ] Delete a unit from a subject cleanly.
- [ ] Admin can open Unit Questions, Question Importer, Quiz Builder, and Quiz Results.

---

## 3. Faculty Workflows

- [ ] Subjects & Units:
  - [ ] Empty faculty state displays **"Create your first subject"** prompt when no subjects exist.
  - [ ] Create subject (`branch`, `semester` 1–8, `name`); duplicate name warning appears when expected.
  - [ ] Open subject -> Add unit, Rename unit, Reorder units up/down; list loads from Room cache and refreshes cleanly.
- [ ] Question Bank & Manual Question Form:
  - [ ] Create question with body/image, 2–4 options (optional option images compressed under 200 KB), single correct option, explanation, optional per-question timer, and **Lock option order** toggle.
  - [ ] Student preview matches authored question.
  - [ ] Edit own question (`quiz_answer_keys` loads for author), Duplicate question, Save & add next, and Soft-remove own unused question.
- [ ] On-Device Question Importer (S11):
  - [ ] Open **Import** menu on Unit Questions screen -> **Format guide** opens and **Copy sample** copies MCQ text.
  - [ ] **Paste text** -> parses valid questions, flags issues (`Missing answer`, `Duplicate in file`/`bank`, etc.), **Needs attention only** filter works, inline edits mark cards ready, **Add questions** saves batch cleanly.
  - [ ] File pickers open for **Word (.docx)**, **PDF**, and **Photos** without storage permission prompts.
- [ ] Quiz Builder (Open & Live):
  - [ ] Create **Open** quiz -> pick & order questions, toggle shuffle questions/options, set optional max attempts, Save as draft -> Publish -> Archive; Delete draft quiz works before attempts.
  - [ ] Create **Live** quiz -> pick start/end date & times, total time and/or per-question default time, max violations (1–10), ranking grace (0–30 min), leaderboard visibility (`Full names` / `Initials` / `Hidden`).
  - [ ] Editing a live quiz that already started or has attempts locks questions/schedule cleanly with notice.
- [ ] Faculty Quiz Results & PDF Export (S9):
  - [ ] Open **Results** on a quiz with attempts -> Summary cards + Score Distribution bar chart render cleanly.
  - [ ] Switch tabs (**Live attempts**, **Practice and replays**, **Questions**), search name/roll, change sort order, toggle **Flagged only**.
  - [ ] **Download PDF** (`ACTION_CREATE_DOCUMENT`) and **Share PDF** generate multi-page A4 PDF without crashing.

---

## 4. Student Workflows

- [ ] Browse Subjects:
  - [ ] Empty state displays **"Nothing here yet"** message.
  - [ ] Published subjects & units load immediately from cache and update cleanly; archived subjects are hidden.
- [ ] Open Quiz Player (S7):
  - [ ] Quiz Detail shows question count, attempts used/allowed, and past attempts list.
  - [ ] Start quiz -> selecting an option switches button to **Check**; unselected shows **Skip**.
  - [ ] Submitting completes attempt -> Result screen shows score/percentage/breakdown -> **Review mistakes** and **Show all questions** toggle work (including removed questions).
  - [ ] Retake creates new attempt until `max_attempts` is reached; **Attempt history** shows past attempts.
- [ ] Live Quiz Player, Leaderboard & Share Card (S8b, S9):
  - [ ] Live quizzes appear under **Live now**, **Upcoming**, or **Ended** sections with live server-synchronized countdowns.
  - [ ] Join Live Quiz -> Lobby screen shows rules -> Player enters immersive fullscreen with screenshots blocked (`FLAG_SECURE`), forward-only **Next**/**Skip**, and auto-saved answers.
  - [ ] Back press prompts **"Leave live quiz?"** forfeit confirmation; leaving app logs a warning or auto-submits when max violations reached.
  - [ ] Live Result withholds scores/answers until `ends_at + 30s`; once unlocked, **Leaderboard**, **Review answers**, **Practice replay**, and **Share result** (`1080x1350` PNG with **Show my name** toggle) work cleanly.

---

## 5. Accessibility, Dark Mode, Recreation Survival & Release Security

- [ ] App stays locked in portrait orientation (`screenOrientation="portrait"`).
- [ ] Toggling Dark Mode or changing `font_scale` (1.0 -> 1.3 / 2.0) preserves the current route and state without returning to Home on:
  - [ ] Question Form (typed question body, options, explanation remain intact).
  - [ ] Open Quiz Player mid-question (same question & selected option remain).
  - [ ] Live Quiz Player mid-question (same question & selected option remain, timers continue without restart, `show_question` is not re-called, and 0 focus-loss violations are logged).
  - [ ] Faculty Quiz Results screen (same screen and selected tab/filters remain).
  - [ ] Import Preview screen (parsed/edited cards remain).
- [ ] At 200% system font scale, Home, Sign-In, Settings, Quiz Builder, Player, and Results screens scroll without clipped text or overlapping buttons.
- [ ] Dark theme (`DarkColorScheme`) maintains readable contrast on cards, inputs, charts, and chips.
- [ ] `.\gradlew.bat lint assembleDebug testDebugUnitTest` passes with 0 lint errors and 0 unit test failures.
- [ ] `.\gradlew.bat assembleRelease` without prod properties fails fast naming missing `SAWAL_PROD_*` / `SAWAL_KEYSTORE_*` properties and never reads `local.properties`.
- [ ] `.\gradlew.bat assembleRelease` with prod properties + keystore completes R8 minification & resource shrinking cleanly.
